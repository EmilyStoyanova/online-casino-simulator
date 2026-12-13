package com.casino.auth.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/auth/registration/complete}. Contract: {@code CompleteRegistrationRequest}.
 * The display name is trimmed here; the password is never changed. {@link PasswordPolicy} checks the
 * password against the display name here; against the email, which comes from the link, in the service.
 */
@Schema(name = "CompleteRegistrationRequest")
@PasswordPolicy
public record CompleteRegistrationRequest(
        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must not be null")
        @Pattern(regexp = VerificationTokenFormat.PATTERN, message = "must be a link token")
        String token,

        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must not be null")
        String password,

        @Schema(requiredMode = REQUIRED)
        @NotBlank(message = "must not be blank")
        @Size(min = 3, max = 30, message = "must be 3 to 30 characters long")
        @Pattern(regexp = "\\P{Cc}*", message = "must not contain control characters")
        String displayName,

        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must be true")
        @AssertTrue(message = "must be true")
        Boolean adultConfirmed,

        // Separate, explicit confirmations (V13): the Terms of Use are accepted, the Privacy Policy is acknowledged.
        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must be true")
        @AssertTrue(message = "must be true")
        Boolean termsAccepted,

        @Schema(requiredMode = REQUIRED)
        @NotNull(message = "must be true")
        @AssertTrue(message = "must be true")
        Boolean privacyAcknowledged) implements PasswordPolicySubject {

    public CompleteRegistrationRequest {
        displayName = displayName == null ? null : displayName.strip();
    }

    @Override
    public String policyPassword() {
        return password;
    }

    @Override
    public String policyEmail() {
        return null;
    }

    @Override
    public String policyDisplayName() {
        return displayName;
    }

    /** Never shows the token or the password. */
    @Override
    public String toString() {
        return "CompleteRegistrationRequest[displayName=" + displayName + ", adultConfirmed=" + adultConfirmed
                + ", termsAccepted=" + termsAccepted + ", privacyAcknowledged=" + privacyAcknowledged + "]";
    }
}
