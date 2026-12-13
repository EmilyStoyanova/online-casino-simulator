package com.casino.auth.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

class CompleteRegistrationRequestValidationTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();
    private static final String TOKEN = "A".repeat(43);
    private static final String PASSWORD = "correct-horse-battery";

    @AfterAll
    static void close() {
        FACTORY.close();
    }

    @Test
    void aCompleteRequestIsValidAndTheDisplayNameIsTrimmed() {
        CompleteRegistrationRequest request = new CompleteRegistrationRequest(TOKEN, PASSWORD, "  Alice ", true, true, true);
        assertThat(request.displayName()).isEqualTo("Alice");
        assertThat(errors(request)).isEmpty();
    }

    @Test
    void theTokenMustHaveTheLinkFormat() {
        for (String token : new String[] {"A".repeat(42), "A".repeat(44), "A".repeat(42) + "=", "A".repeat(42) + "+"}) {
            assertThat(errors(new CompleteRegistrationRequest(token, PASSWORD, "Alice", true, true, true))).containsExactly("token: must be a link token");
        }
    }

    @Test
    void thePasswordPolicyAppliesWithoutTheEmail() {
        assertThat(errors(new CompleteRegistrationRequest(TOKEN, "Alice Wonderland", "alice wonderland", true, true, true)))
                .containsExactly("password: must not equal the display name");
        assertThat(errors(new CompleteRegistrationRequest(TOKEN, "short", "Alice", true, true, true)))
                .containsExactly("password: must be at least 12 characters long");
    }

    @Test
    void everyPropertyIsRequiredAndToStringShowsNoSecret() {
        assertThat(errors(new CompleteRegistrationRequest(null, null, null, null, null, null))).containsExactlyInAnyOrder("token: must not be null",
                "password: must not be null", "displayName: must not be blank", "adultConfirmed: must be true",
                "termsAccepted: must be true", "privacyAcknowledged: must be true");
        assertThat(new CompleteRegistrationRequest(TOKEN, PASSWORD, "Alice", true, true, true).toString()).doesNotContain(TOKEN, PASSWORD);
        assertThat(new ConfirmEmailVerificationRequest(TOKEN, PASSWORD).toString()).doesNotContain(TOKEN, PASSWORD);
    }

    private static List<String> errors(Object request) {
        return VALIDATOR.validate(request).stream().map(v -> v.getPropertyPath() + ": " + v.getMessage()).toList();
    }
}
