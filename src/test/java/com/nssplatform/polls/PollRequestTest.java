package com.nssplatform.polls;

import com.nssplatform.polls.dto.PollRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PollRequestTest {
    @Test
    void validatesRequest() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var request = new PollRequest();
            assertThat(validator.validate(request)).extracting(v -> v.getPropertyPath().toString())
                .contains("question", "options");
            request.setQuestion("Which date works?");
            request.setOptions(java.util.List.of("Monday", "Tuesday"));
            assertThat(validator.validate(request)).isEmpty();
        }
    }
}
