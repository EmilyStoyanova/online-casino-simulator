package com.casino;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import com.casino.auth.service.EmailOutboxWorker;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The registration of a player through the real API, as a browser does it: start with the email,
 * deliver the queued email (the outbox worker, run explicitly), read the link from the recorded message,
 * complete the registration. Every request gets a fresh CSRF token.
 */
public final class EmailFlow {

    public static final String REGISTER = "/api/v1/auth/register";
    public static final String COMPLETE = "/api/v1/auth/registration/complete";
    public static final String CONFIRM = "/api/v1/auth/email-verification/confirm";
    public static final String RESEND = "/api/v1/auth/email-verification/resend";
    public static final String CHECK_REGISTRATION = "/api/v1/auth/registration/check";
    public static final String CHECK_VERIFICATION = "/api/v1/auth/email-verification/check";

    private final MockMvc mockMvc;
    private final EmailOutboxWorker worker;
    private final RecordingEmailSender mail;

    public EmailFlow(MockMvc mockMvc, EmailOutboxWorker worker, RecordingEmailSender mail) {
        this.mockMvc = mockMvc;
        this.worker = worker;
        this.mail = mail;
    }

    public MockHttpServletResponse register(String email, String clientIp) throws Exception {
        return post(REGISTER, "{\"email\":\"" + email + "\"}", clientIp);
    }

    public MockHttpServletResponse complete(String token, String password, String displayName, String clientIp) throws Exception {
        return post(COMPLETE, completeBody(token, password, displayName, true), clientIp);
    }

    public MockHttpServletResponse confirm(String token, String password, String clientIp) throws Exception {
        return post(CONFIRM, "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}", clientIp);
    }

    /** A read-only link check: {@code path} is {@link #CHECK_REGISTRATION} or {@link #CHECK_VERIFICATION}. */
    public MockHttpServletResponse check(String path, String token, String clientIp) throws Exception {
        return post(path, "{\"token\":\"" + token + "\"}", clientIp);
    }

    public MockHttpServletResponse resend(String email, String clientIp) throws Exception {
        return post(RESEND, "{\"email\":\"" + email + "\"}", clientIp);
    }

    /** Runs the outbox worker and returns the newest link token sent to {@code email}. */
    public String deliverToken(String email) {
        worker.processDueEmails();
        return mail.latestToken(email).orElseThrow(() -> new AssertionError("No link was sent to the address"));
    }

    /** Registers and completes a player; returns the completion response ({@code 201}). */
    public MockHttpServletResponse registerPlayer(String email, String password, String displayName, String clientIp)
            throws Exception {
        MockHttpServletResponse started = register(email, clientIp);
        assertThat(started.getStatus()).as(started.getContentAsString(StandardCharsets.UTF_8)).isEqualTo(202);
        MockHttpServletResponse completed = complete(deliverToken(email.strip().toLowerCase()), password, displayName, clientIp);
        assertThat(completed.getStatus()).as(completed.getContentAsString(StandardCharsets.UTF_8)).isEqualTo(201);
        return completed;
    }

    public MockHttpServletResponse post(String path, String json, String clientIp) throws Exception {
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                        .contentType(MediaType.APPLICATION_JSON).content(json).with(csrf)
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andReturn().getResponse();
    }

    public static String completeBody(String token, String password, String displayName, boolean adultConfirmed) {
        return """
                {"token":"%s","password":"%s","displayName":"%s","adultConfirmed":%s,"termsAccepted":true,"privacyAcknowledged":true}"""
                .formatted(token, password, displayName, adultConfirmed);
    }
}
