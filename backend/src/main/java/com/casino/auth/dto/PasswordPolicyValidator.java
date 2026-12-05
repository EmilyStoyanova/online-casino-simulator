package com.casino.auth.dto;

import java.nio.charset.StandardCharsets;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Checks {@link PasswordPolicy}; each broken rule is one error of the {@code password} property. */
public class PasswordPolicyValidator implements ConstraintValidator<PasswordPolicy, PasswordPolicySubject> {

    static final int MIN_CHARACTERS = 12;
    static final int MAX_UTF8_BYTES = 72;
    static final String PASSWORD = "password";

    /** The message of the rule that the password must not equal the email. */
    public static final String EQUALS_EMAIL = "must not equal the email";

    @Override
    public boolean isValid(PasswordPolicySubject request, ConstraintValidatorContext context) {
        String password = request == null ? null : request.policyPassword();
        if (password == null) {
            // Reported by @NotNull.
            return true;
        }
        context.disableDefaultConstraintViolation();
        boolean valid = true;
        if (password.codePointCount(0, password.length()) < MIN_CHARACTERS) {
            valid = reject(context, "must be at least " + MIN_CHARACTERS + " characters long");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_UTF8_BYTES) {
            valid = reject(context, "must be at most " + MAX_UTF8_BYTES + " bytes long in UTF-8");
        }
        if (CommonPasswords.contains(password)) {
            valid = reject(context, "must not be a commonly used password");
        }
        if (matches(password, request.policyEmail())) {
            valid = reject(context, EQUALS_EMAIL);
        }
        if (matches(password, request.policyDisplayName())) {
            valid = reject(context, "must not equal the display name");
        }
        return valid;
    }

    /** Whether the password equals {@code other}, ignoring case and surrounding whitespace (the rule above). */
    public static boolean matches(String password, String other) {
        return other != null && password.strip().equalsIgnoreCase(other.strip());
    }

    private static boolean reject(ConstraintValidatorContext context, String message) {
        context.buildConstraintViolationWithTemplate(message).addPropertyNode(PASSWORD).addConstraintViolation();
        return false;
    }
}
