package com.nssplatform.events;

import com.nssplatform.events.dto.EventRequest;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EventRequestTest {
    @Test
    void validatesRequest() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var request = new EventRequest();
            assertThat(validator.validate(request)).extracting(v -> v.getPropertyPath().toString())
                .contains("title", "category");
        }
    }
}
