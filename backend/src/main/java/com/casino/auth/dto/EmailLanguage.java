package com.casino.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Language of the emails sent for a request ({@code EmailLanguage} in {@code openapi.yaml}). The
 * constants are lower case because they are the JSON values and the values stored in {@code email_outbox}.
 */
@Schema(name = "EmailLanguage", enumAsRef = true, defaultValue = "en")
@SuppressWarnings("java:S115")
public enum EmailLanguage {
    en,
    bg;

    /** {@code en} when the request did not choose. */
    public static EmailLanguage orDefault(EmailLanguage language) {
        return language == null ? en : language;
    }
}
