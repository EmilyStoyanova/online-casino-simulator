package com.casino.auth.service;

import java.net.URI;

import com.casino.auth.config.SecurityProperties;
import com.casino.auth.config.VerificationProperties;
import org.springframework.stereotype.Component;

/**
 * The frontend URLs that emails link to, from {@code APP_PUBLIC_BASE_URL}. The token is put in the URL
 * <em>fragment</em> ({@code #token=…}): browsers never send the fragment to a server or in a
 * {@code Referer}, so it reaches neither web server logs nor other sites. (A click-tracking redirect of
 * the email provider still sees the whole link; see docs/security for that limitation.)
 *
 * <p>The base URL is checked at start-up: an absolute {@code http}/{@code https} origin without path,
 * query, fragment or user info, and {@code https} on a public deployment ({@code app.security.https-only}).
 */
@Component
public class VerificationLinks {

    static final String COMPLETE_REGISTRATION_PATH = "/complete-registration";
    static final String VERIFY_EMAIL_PATH = "/verify-email";
    static final String LOGIN_PATH = "/login";

    private final String origin;

    public VerificationLinks(VerificationProperties properties, SecurityProperties security) {
        URI base = properties.publicBaseUrl();
        String scheme = base.getScheme() == null ? "" : base.getScheme().toLowerCase(java.util.Locale.ROOT);
        boolean valid = (scheme.equals("http") || scheme.equals("https")) && base.getHost() != null
                && base.getRawUserInfo() == null && base.getRawQuery() == null && base.getRawFragment() == null
                && (base.getRawPath() == null || base.getRawPath().isEmpty() || base.getRawPath().equals("/"));
        if (!valid) {
            throw new IllegalStateException("APP_PUBLIC_BASE_URL must be an http(s) origin without path, query or "
                    + "fragment, e.g. https://casino.example");
        }
        if (security.httpsOnly() && !scheme.equals("https")) {
            throw new IllegalStateException("APP_PUBLIC_BASE_URL must use https on a public deployment");
        }
        this.origin = scheme + "://" + base.getRawAuthority();
    }

    String completeRegistration(String token) {
        return origin + COMPLETE_REGISTRATION_PATH + "#token=" + token;
    }

    String verifyEmail(String token) {
        return origin + VERIFY_EMAIL_PATH + "#token=" + token;
    }

    String login() {
        return origin + LOGIN_PATH;
    }
}
