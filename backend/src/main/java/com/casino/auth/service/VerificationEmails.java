package com.casino.auth.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.Properties;

import com.casino.auth.config.VerificationProperties;
import com.casino.auth.dto.EmailLanguage;
import com.casino.common.email.service.EmailMessage;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * The emails of registration and email verification, in English and Bulgarian: a shared HTML layout
 * ({@code email/layout.html}, navy and gold, table layout with inline styles for email clients, no
 * images or tracking pixels) and the texts of {@code email/messages_<language>.properties}. Every email
 * has a plain-text alternative with the same content.
 *
 * <p>Links are shown twice: as the button and as plain text that is not a hyperlink (an email
 * provider's click tracking rewrites hyperlinks only). All inserted values are HTML-escaped.
 * Loaded and checked at start-up, so a missing text fails the start instead of an email.
 */
@Component
class VerificationEmails {

    private static final String[] KEYS = {"subject", "preheader", "heading", "intro", "button", "notice"};
    private static final String[] PREFIXES = {"registration", "verification", "exists"};

    private final String layout;
    private final Map<EmailLanguage, Properties> texts = new EnumMap<>(EmailLanguage.class);
    private final String hours;

    VerificationEmails(VerificationProperties properties) {
        this.layout = read("email/layout.html");
        for (EmailLanguage language : EmailLanguage.values()) {
            Properties loaded = new Properties();
            try (InputStream in = new ClassPathResource("email/messages_" + language.name() + ".properties").getInputStream()) {
                loaded.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            } catch (IOException ex) {
                throw new UncheckedIOException("Email texts for " + language + " are missing", ex);
            }
            for (String prefix : PREFIXES) {
                for (String key : KEYS) {
                    require(loaded, language, prefix + "." + key);
                }
            }
            require(loaded, language, "footer");
            require(loaded, language, "fallback");
            texts.put(language, loaded);
        }
        this.hours = Long.toString(properties.tokenTtl().toHours());
    }

    EmailMessage registrationLink(String to, EmailLanguage language, String link) {
        return compose("registration", "registration-link", to, language, null, link);
    }

    EmailMessage verificationLink(String to, EmailLanguage language, String displayName, String link) {
        return compose("verification", "verification-link", to, language, displayName, link);
    }

    EmailMessage accountExists(String to, EmailLanguage language, String displayName, String loginUrl) {
        return compose("exists", "account-exists", to, language, displayName, loginUrl);
    }

    private EmailMessage compose(String prefix, String tag, String to, EmailLanguage language, String displayName, String link) {
        Properties text = texts.get(language);
        String subject = fill(text.getProperty(prefix + ".subject"), displayName);
        String heading = fill(text.getProperty(prefix + ".heading"), displayName);
        String intro = fill(text.getProperty(prefix + ".intro"), displayName);
        String button = fill(text.getProperty(prefix + ".button"), displayName);
        String notice = fill(text.getProperty(prefix + ".notice"), displayName);
        String fallback = text.getProperty("fallback");
        String footer = text.getProperty("footer");

        String action = """
                <table role="presentation" cellpadding="0" cellspacing="0" border="0" style="margin:0 0 20px 0;">
                <tr><td style="border-radius:8px;background-color:#e5b85c;">\
                <a href="%s" style="display:inline-block;padding:12px 24px;font-family:Arial,Helvetica,sans-serif;\
                font-size:16px;line-height:24px;font-weight:bold;color:#12162e;text-decoration:none;border-radius:8px;">%s</a>\
                </td></tr>
                </table>
                <p style="margin:0 0 6px 0;font-size:14px;line-height:21px;">%s</p>
                <p style="margin:0 0 20px 0;font-family:Consolas,Menlo,monospace;font-size:13px;line-height:20px;\
                word-break:break-all;color:#fff0ce;">%s</p>""".formatted(
                HtmlUtils.htmlEscape(link), html(button), html(fallback), html(link));
        String htmlContent = layout
                .replace("{{lang}}", language.name())
                .replace("{{subject}}", html(subject))
                .replace("{{preheader}}", html(fill(text.getProperty(prefix + ".preheader"), displayName)))
                .replace("{{heading}}", html(heading))
                .replace("{{intro}}", html(intro))
                .replace("{{notice}}", html(notice))
                .replace("{{footer}}", html(footer))
                .replace("{{action}}", action);
        String textContent = heading + "\n\n" + intro + "\n\n" + button + ":\n" + link + "\n\n" + notice
                + "\n\n--\n" + footer + "\n";
        return new EmailMessage(to, subject, htmlContent, textContent, tag);
    }

    private String fill(String template, String displayName) {
        return template.replace("{hours}", hours).replace("{name}", displayName == null ? "" : displayName);
    }

    private static String html(String value) {
        return HtmlUtils.htmlEscape(value, StandardCharsets.UTF_8.name());
    }

    private static void require(Properties properties, EmailLanguage language, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Email text " + key + " is missing for " + language);
        }
    }

    private static String read(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException("Email layout " + path + " is missing", ex);
        }
    }
}
