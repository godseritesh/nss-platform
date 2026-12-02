package com.nssplatform.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nssplatform.auth.entity.User;
import com.nssplatform.auth.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityIntegrationTest {
    private static final String PASSWORD = "Integration123!";
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper json;

    @Test
    void directoryOmitsCredentialsAndDeletedAdminLosesAccess() throws Exception {
        User removed = admin("removed-admin@example.test");
        removed.setResetToken("dummy-reset-value");
        users.saveAndFlush(removed);
        Cookie oldSession = login(removed.getEmail());
        Cookie activeSession = login(admin("active-admin@example.test").getEmail());

        var response = mvc.perform(get("/api/admin/users").cookie(oldSession))
            .andExpect(status().isOk()).andReturn().getResponse();
        var listed = json.readTree(response.getContentAsString()).path("content");
        assertThat(listed).isNotEmpty();
        for (var entry : listed) {
            assertThat(entry.properties()).extracting(Map.Entry::getKey)
                .containsExactlyInAnyOrder("id", "name", "email", "role");
        }

        mvc.perform(delete("/api/admin/users/{id}", removed.getId()).cookie(activeSession))
            .andExpect(status().isNoContent());
        mvc.perform(get("/api/admin/users").cookie(oldSession)).andExpect(status().isForbidden());

        admin(removed.getEmail());
        try {
            mvc.perform(get("/api/admin/users").cookie(oldSession)).andExpect(status().isForbidden());
        } finally {
            users.findByEmail(removed.getEmail()).ifPresent(users::delete);
        }
    }

    @Test
    void passwordChangeRevokesOldSessionAndRefreshesCurrentCookie() throws Exception {
        Cookie oldSession = login(admin("password-change@example.test").getEmail());
        var response = mvc.perform(put("/api/profile").cookie(oldSession).contentType(APPLICATION_JSON)
                .content("""
                    {"currentPassword":"Integration123!","newPassword":"Replacement123!"}
                    """))
            .andExpect(status().isOk()).andReturn().getResponse();
        Cookie refreshed = response.getCookie("nss_token");
        assertThat(refreshed).isNotNull();
        mvc.perform(get("/api/admin/users").cookie(oldSession)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users").cookie(refreshed)).andExpect(status().isOk());
    }

    @Test
    void passwordResetRevokesExistingSession() throws Exception {
        User user = admin("password-reset@example.test");
        user.setResetToken("fixture-reset-token");
        user.setResetTokenExpiry(LocalDateTime.now().plusMinutes(5));
        users.saveAndFlush(user);
        Cookie oldSession = login(user.getEmail());

        mvc.perform(post("/api/auth/reset-password").contentType(APPLICATION_JSON).content("""
                {"token":"fixture-reset-token","newPassword":"Replacement123!"}
                """))
            .andExpect(status().isOk());
        mvc.perform(get("/api/admin/users").cookie(oldSession)).andExpect(status().isForbidden());
    }

    @Test
    void fulfillmentStopsNewDonorInterestAndPreservesCount() throws Exception {
        Cookie session = login(admin("fulfillment-admin@example.test").getEmail());
        var response = mvc.perform(post("/api/blood-requests").cookie(session).contentType(APPLICATION_JSON)
                .content("""
                    {"patientName":"Test Patient","bloodGroup":"A_POS","unitsNeeded":1,
                    "hospital":"Test Hospital","city":"Pune","district":"Pune","contactName":"Test Contact",
                    "contactPhone":"9000000000","urgency":"STANDARD"}
                    """))
            .andExpect(status().isCreated()).andReturn().getResponse();
        long id = json.readTree(response.getContentAsString()).path("id").longValue();
        String interest = """
            {"name":"Test Donor","phone":"9000000001"}
            """;

        mvc.perform(post("/api/blood-requests/{id}/interest", id).contentType(APPLICATION_JSON).content(interest))
            .andExpect(status().isCreated());
        mvc.perform(patch("/api/blood-requests/{id}/fulfill", id).cookie(session))
            .andExpect(status().isNoContent());
        mvc.perform(post("/api/blood-requests/{id}/interest", id).contentType(APPLICATION_JSON).content(interest))
            .andExpect(status().isConflict());
        mvc.perform(get("/api/blood-requests/{id}", id))
            .andExpect(status().isOk()).andExpect(jsonPath("$.donorCount").value(1));
    }

    @Test
    void adminCanCreateEventAndPollWithValidRequests() throws Exception {
        Cookie session = login(admin("event-admin@example.test").getEmail());
        mvc.perform(post("/api/admin/events").cookie(session).contentType(APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest());
        var response = mvc.perform(post("/api/admin/events").cookie(session).contentType(APPLICATION_JSON)
                .content("""
                    {"title":"Test Event","category":"CAMPUS_EVENT"}
                    """))
            .andExpect(status().isCreated()).andReturn().getResponse();
        long eventId = json.readTree(response.getContentAsString()).path("id").longValue();
        mvc.perform(post("/api/admin/events/{id}/polls", eventId).cookie(session)
                .contentType(APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/admin/events/{id}/polls", eventId).cookie(session).contentType(APPLICATION_JSON)
                .content("""
                    {"question":"Which day?","options":["Monday","Tuesday"]}
                    """))
            .andExpect(status().isCreated());
    }

    private User admin(String email) {
        return users.saveAndFlush(User.builder().name("Test Administrator").email(email)
            .role(User.Role.ROLE_ADMIN).passwordHash(passwords.encode(PASSWORD)).build());
    }

    private Cookie login(String email) throws Exception {
        var response = mvc.perform(post("/api/auth/login").contentType(APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
            .andExpect(status().isOk()).andReturn().getResponse();
        Cookie cookie = response.getCookie("nss_token");
        assertThat(cookie).isNotNull();
        return cookie;
    }
}
