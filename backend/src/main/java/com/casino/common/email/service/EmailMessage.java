package com.casino.common.email.service;

import java.util.Objects;

/**
 * One transactional email: a single recipient, an HTML part and a plain-text alternative.
 *
 * <p>The bodies may contain a secret link (a verification token), so {@link #toString()} shows neither
 * the bodies nor the recipient: the message can never end up in a log by accident.
 *
 * @param to          recipient address (normalised)
 * @param subject     subject line
 * @param htmlContent HTML part
 * @param textContent plain-text part
 * @param tag         category for the provider's statistics (no personal data), e.g. {@code registration-link}
 */
public record EmailMessage(String to, String subject, String htmlContent, String textContent, String tag) {

    public EmailMessage {
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(htmlContent, "htmlContent");
        Objects.requireNonNull(textContent, "textContent");
        Objects.requireNonNull(tag, "tag");
    }

    @Override
    public String toString() {
        return "EmailMessage[tag=" + tag + "]";
    }
}
