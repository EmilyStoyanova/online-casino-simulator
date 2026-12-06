package com.casino.auth.config;

import java.io.IOException;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The client address of requests that arrive through the Vercel frontend (B1 of
 * infrastructure/production-rollout.md). Throttling keys on {@code request.getRemoteAddr()}; behind Render
 * that is the platform proxy, shared by every client.
 *
 * <p>The Vercel rewrite sets {@code X-Origin-Secret} on every proxied request ({@code frontend/vercel.json},
 * a {@code set} transform, so a visitor cannot supply it) and overwrites {@code X-Forwarded-For} with the
 * visitor's address. Render's proxy only appends to that header. Therefore, and only when the secret
 * matches, the <strong>left-most</strong> {@code X-Forwarded-For} entry is the visitor's address as Vercel
 * wrote it, and this filter makes {@code getRemoteAddr()} return it. Every other request (no or a wrong
 * secret, for example one sent to Render directly) keeps the TCP peer, so a client-supplied header never
 * chooses the address: requests that bypass Vercel all share the proxy's address, as before.
 *
 * <p>An IPv6 address is reduced to its /64 network, the smallest block one subscriber usually gets, so
 * that rotating addresses within it does not escape a limit. An entry that is not an IP literal (a host
 * name, a port, a zone id, {@code unknown}) is ignored. The secret header is hidden from everything after
 * this filter, and no value is ever logged. Without configured secrets the filter does nothing.
 */
public class TrustedProxyClientAddressFilter extends OncePerRequestFilter {

    static final String SECRET_HEADER = "X-Origin-Secret";
    static final String FORWARDED_FOR = "X-Forwarded-For";
    /** {@code openssl rand -hex 32} gives 64 characters. */
    static final int MIN_SECRET_LENGTH = 32;

    private static final Pattern IPV4 = Pattern.compile(
            "(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(\\.(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}");
    private static final Pattern IPV6_CHARACTERS = Pattern.compile("[0-9A-Fa-f:.]{2,45}");

    private final List<byte[]> secretDigests;

    public TrustedProxyClientAddressFilter(List<String> secrets) {
        this.secretDigests = secrets.stream()
                .filter(secret -> !secret.isBlank())
                .map(secret -> {
                    if (secret.length() < MIN_SECRET_LENGTH || !secret.equals(secret.strip())
                            || secret.contains("\"") || secret.contains("'")) {
                        throw new IllegalStateException("APP_SECURITY_ORIGIN_SECRET must contain values of at least "
                                + MIN_SECRET_LENGTH + " characters without spaces or quotes (openssl rand -hex 32)");
                    }
                    return sha256(secret);
                })
                .toList();
    }

    /** At least one secret is configured, so requests from the frontend proxy can be recognised. */
    public boolean enabled() {
        return !secretDigests.isEmpty();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String client = enabled() && fromTrustedProxy(request.getHeader(SECRET_HEADER))
                ? clientKey(request.getHeader(FORWARDED_FOR))
                : null;
        chain.doFilter(client == null ? request : new ProxiedRequest(request, client), response);
    }

    private boolean fromTrustedProxy(String presented) {
        if (presented == null) {
            return false;
        }
        byte[] digest = sha256(presented);
        boolean match = false;
        for (byte[] secret : secretDigests) {
            // Equal-length digests compared in constant time; every secret is checked.
            match |= MessageDigest.isEqual(secret, digest);
        }
        return match;
    }

    /**
     * The throttling address of the left-most {@code X-Forwarded-For} entry, or {@code null} if it is not
     * an IP literal.
     */
    static String clientKey(String forwardedFor) {
        if (forwardedFor == null) {
            return null;
        }
        int comma = forwardedFor.indexOf(',');
        String first = (comma < 0 ? forwardedFor : forwardedFor.substring(0, comma)).strip();
        if (IPV4.matcher(first).matches()) {
            return first;
        }
        // Only hex digits, colons and dots, with at least one colon: parsed as a literal, never resolved.
        if (!first.contains(":") || !IPV6_CHARACTERS.matcher(first).matches()) {
            return null;
        }
        InetAddress address;
        try {
            address = InetAddress.getByName(first);
        } catch (UnknownHostException e) {
            return null;
        }
        if (!(address instanceof Inet6Address)) {
            return address.getHostAddress(); // an IPv4-mapped IPv6 literal
        }
        byte[] network = address.getAddress();
        Arrays.fill(network, 8, 16, (byte) 0);
        try {
            return InetAddress.getByAddress(network).getHostAddress() + "/64";
        } catch (UnknownHostException e) {
            return null; // not reachable: 16 bytes are always a valid IPv6 address
        }
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** The request with the visitor's address and without the secret header. */
    private static final class ProxiedRequest extends HttpServletRequestWrapper {

        private final String client;

        ProxiedRequest(HttpServletRequest request, String client) {
            super(request);
            this.client = client;
        }

        @Override
        public String getRemoteAddr() {
            return client;
        }

        @Override
        public String getRemoteHost() {
            return client;
        }

        @Override
        public String getHeader(String name) {
            return SECRET_HEADER.equalsIgnoreCase(name) ? null : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            return SECRET_HEADER.equalsIgnoreCase(name) ? Collections.emptyEnumeration() : super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            Enumeration<String> names = super.getHeaderNames();
            if (names == null) {
                return null; // the container does not expose header names
            }
            return Collections.enumeration(Collections.list(names).stream()
                    .filter(name -> !SECRET_HEADER.equalsIgnoreCase(name))
                    .toList());
        }
    }
}
