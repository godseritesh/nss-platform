package com.nssplatform.auth;

import com.nssplatform.auth.dto.RegisterRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RegisterRequestTest {
    @Test
    void validatesRequest() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var request = new RegisterRequest();
            assertThat(validator.validate(request)).extracting(v -> v.getPropertyPath().toString())
                .contains("name", "email", "password");
            request.setName("Test User");
            request.setEmail("validation@example.test");
            request.setPassword("Valid123!");
            assertThat(validator.validate(request)).isEmpty();
        }
    }
}
