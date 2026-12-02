package com.nssplatform.blood;

import com.nssplatform.blood.dto.BloodRequestForm;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BloodRequestFormTest {
    @Test
    void validatesRequest() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var request = new BloodRequestForm();
            assertThat(validator.validate(request)).extracting(v -> v.getPropertyPath().toString())
                .contains("patientName", "bloodGroup", "contactPhone", "urgency");
        }
    }
}
