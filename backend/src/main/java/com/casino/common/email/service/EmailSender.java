package com.casino.common.email.service;

/**
 * Sends transactional emails. Implementations: {@link BrevoEmailSender} (Brevo REST API) and
 * {@link FileEmailSender} (local development and end-to-end tests: files instead of emails). Automated
 * tests replace the sender with an in-memory recorder, so they can never reach a real provider.
 *
 * <p>Implementations never throw for delivery problems; they report them as a {@link DeliveryResult}.
 * They never log the recipient, the bodies or credentials.
 */
public interface EmailSender {

    DeliveryResult send(EmailMessage message);
}
