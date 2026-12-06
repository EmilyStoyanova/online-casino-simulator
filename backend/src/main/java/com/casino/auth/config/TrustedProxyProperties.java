package com.casino.auth.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The frontend proxy whose client address is trusted ({@code app.security.trusted-proxy.*}).
 *
 * @param secrets the values of the {@code X-Origin-Secret} header that the Vercel rewrite sets on every
 *                proxied request ({@code APP_SECURITY_ORIGIN_SECRET}, comma-separated so that a new value
 *                can be added before the old one is removed). Empty by default: no proxy is trusted and the
 *                client address stays the TCP peer, as before. Never committed.
 */
@ConfigurationProperties(prefix = "app.security.trusted-proxy")
public record TrustedProxyProperties(@DefaultValue List<String> secrets) {
}
