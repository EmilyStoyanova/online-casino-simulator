package com.casino.auth.dto;

/**
 * A value checked by {@link PasswordPolicy}. The accessor names are not bean properties, so they never
 * appear in a JSON body or the generated API description.
 */
public interface PasswordPolicySubject {

    String policyPassword();

    /** @return the email, or {@code null} if the subject has none (it is then checked elsewhere) */
    String policyEmail();

    String policyDisplayName();
}
