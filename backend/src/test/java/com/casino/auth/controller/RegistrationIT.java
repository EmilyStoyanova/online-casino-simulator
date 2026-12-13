package com.casino.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.casino.Concurrency;
import com.casino.EmailFlow;
import com.casino.RealCsrfToken;
import com.casino.RecordingEmailSender;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.auth.service.EmailOutboxWorker;
import com.casino.common.email.service.EmailMessage;
import com.casino.common.exception.ProblemCode;
import com.casino.contract.OpenApiContract;
import com.casino.user.dto.UserRegistered;
import com.casino.wallet.service.WalletService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.core.util.Json31;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Registration with email verification end to end (FR-1, V11) with the real filter chain, Spring Session
 * JDBC, PostgreSQL and the outbox worker; emails go to the in-memory {@link RecordingEmailSender}. The
 * start ({@code POST /api/v1/auth/register}) only queues an email; the account, its wallet and its
 * verified address come into existence when the address owner completes the registration from the link
 * ({@code POST /api/v1/auth/registration/complete}). Neither creates a session.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@RecordApplicationEvents
@ExtendWith(OutputCaptureExtension.class)
class RegistrationIT {

    private static final String REGISTER = EmailFlow.REGISTER;
    private static final String COMPLETE = EmailFlow.COMPLETE;
    private static final String PASSWORD = "correct-horse-battery-7f3a";
    private static final OpenApiContract CONTRACT = OpenApiContract.load();

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TestDatabase testDatabase;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ApplicationEvents events;

    @Autowired
    private EmailOutboxWorker worker;

    @Autowired
    private RecordingEmailSender mail;

    /** The real service; one test makes it fail after it has written the wallet. */
    @MockitoSpyBean
    private WalletService walletService;

    private RealCsrfToken csrf;
    private EmailFlow flow;

    @BeforeEach
    void setUp() throws Exception {
        csrf = RealCsrfToken.fetch(mockMvc);
        flow = new EmailFlow(mockMvc, worker, mail);
        mail.reset();
    }

    @AfterEach
    void deleteRows() {
        testDatabase.reset();
    }

    // ------------------------------------------------------------------ start

    @Test
    void theStartQueuesALinkAndCreatesNoAccountWalletOrSession() throws Exception {
        MockHttpServletResponse response = perform(register("{\"email\":\"alice@example.com\",\"language\":\"bg\"}", "192.0.2.1"));

        assertThat(response.getStatus()).as(content(response)).isEqualTo(202);
        assertThat(CONTRACT.validateResponse(REGISTER, "POST", 202, response.getContentType(), content(response))).isEmpty();
        assertThat(json(response).path("email").asText()).isEqualTo("alice@example.com");
        assertThat(response.getHeaders(HttpHeaders.SET_COOKIE)).noneMatch(cookie -> cookie.startsWith("SESSION="));
        assertThat(count("users")).isZero();
        assertThat(walletRows()).isEqualTo("0 wallets, 0 entries");
        assertThat(jdbcTemplate.queryForMap("SELECT kind, email, user_id, language, state FROM email_outbox"))
                .containsEntry("kind", "REGISTRATION_LINK").containsEntry("email", "alice@example.com")
                .containsEntry("user_id", null).containsEntry("language", "bg").containsEntry("state", "PENDING");
        // Nothing is sent by the request itself.
        assertThat(mail.attempts()).isZero();

        worker.processDueEmails();

        EmailMessage message = mail.messagesTo("alice@example.com").getFirst();
        assertThat(message.subject()).isEqualTo("Завършете регистрацията си");
        assertThat(message.textContent()).contains("https://casino.test/complete-registration#token=");
        assertThat(jdbcTemplate.queryForObject("SELECT state FROM email_outbox", String.class)).isEqualTo("SENT");
        // Only the hash is stored, never the token.
        String token = mail.latestToken("alice@example.com").orElseThrow();
        Map<String, Object> stored = jdbcTemplate.queryForMap("SELECT * FROM email_verification_tokens");
        assertThat(stored).containsEntry("purpose", "REGISTRATION").containsEntry("email", "alice@example.com")
                .containsEntry("user_id", null).containsEntry("consumed_at", null);
        assertThat((byte[]) stored.get("token_hash")).hasSize(32);
        assertThat(new String((byte[]) stored.get("token_hash"), StandardCharsets.ISO_8859_1)).doesNotContain(token);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM email_verification_tokens t, email_outbox o
                 WHERE position(convert_to(?, 'UTF8') in t.token_hash) > 0
                    OR row_to_json(t)::text LIKE '%' || ? || '%' OR row_to_json(o)::text LIKE '%' || ? || '%'""",
                Integer.class, token, token, token)).isZero();
    }

    @Test
    void everyAddressGetsTheSameAnswerButOnlyItsOwnerSeesTheDifference() throws Exception {
        UUID active = flowPlayer("active@example.com");
        jdbcTemplate.update("INSERT INTO users (email, password_hash, display_name, adult_confirmed_at, status) "
                + "VALUES ('disabled@example.com', '{bcrypt}x', 'Disabled', now(), 'DISABLED')");
        mail.reset();

        List<MockHttpServletResponse> responses = new ArrayList<>();
        for (String email : List.of("new@example.com", "active@example.com", "disabled@example.com")) {
            responses.add(perform(register("{\"email\":\"" + email + "\"}", "192.0.2.2")));
        }

        for (int i = 0; i < responses.size(); i++) {
            MockHttpServletResponse response = responses.get(i);
            assertThat(response.getStatus()).isEqualTo(202);
            assertThat(response.getHeaderNames()).isEqualTo(responses.getFirst().getHeaderNames());
            assertThat(response.getContentType()).isEqualTo(responses.getFirst().getContentType());
            assertThat(json(response).fieldNames()).toIterable().containsExactly("email");
        }
        worker.processDueEmails();
        assertThat(mail.messagesTo("new@example.com")).singleElement()
                .satisfies(message -> assertThat(message.tag()).isEqualTo("registration-link"));
        assertThat(mail.messagesTo("active@example.com")).singleElement().satisfies(message -> {
            assertThat(message.tag()).isEqualTo("account-exists");
            assertThat(message.textContent()).contains("https://casino.test/login").doesNotContain("#token=");
        });
        assertThat(mail.messagesTo("disabled@example.com")).isEmpty();
        // Nothing about the existing accounts changed.
        assertThat(jdbcTemplate.queryForObject("SELECT display_name FROM users WHERE id = ?", String.class, active))
                .isEqualTo("Active");
        assertThat(count("users")).isEqualTo(2);
    }

    @Test
    void repeatedStartsQueueOneEmailAtATime() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.3")).getStatus()).isEqualTo(202);
        }

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM email_outbox WHERE state = 'PENDING'", Integer.class))
                .isOne();
    }

    @Test
    void theEmailIsTrimmedAndLowerCased() throws Exception {
        MockHttpServletResponse response = perform(register("{\"email\":\"  Alice@Example.COM \"}", "192.0.2.4"));

        assertThat(json(response).path("email").asText()).isEqualTo("alice@example.com");
        assertThat(jdbcTemplate.queryForObject("SELECT email FROM email_outbox", String.class)).isEqualTo("alice@example.com");
    }

    @Test
    void invalidStartsAreRejectedAndNothingIsQueued() throws Exception {
        String tooLongEmail = "alice@" + (("a".repeat(61) + ".").repeat(4)) + "com";
        Map<String, String> cases = Map.of(
                "{}", "email: must not be blank",
                "{\"email\":\"not-an-email\"}", "email: must be a valid email address",
                "{\"email\":\"alïce@example.com\"}", "email: must be a valid email address",
                "{\"email\":\"" + tooLongEmail + "\"}", "email: must be at most 254 characters long");
        int i = 0;
        for (Map.Entry<String, String> invalid : cases.entrySet()) {
            MockHttpServletResponse response = perform(register(invalid.getKey(), "198.51.100." + (++i)));
            expectProblem(response, ProblemCode.VALIDATION_FAILED);
            assertThat(errors(response)).as(invalid.getKey()).containsExactly(invalid.getValue());
        }
        expectProblem(perform(register("{\"email\":\"a@example.com\",\"language\":\"de\"}", "198.51.100.9")),
                ProblemCode.MALFORMED_REQUEST);
        expectProblem(perform(register("{\"email\":", "198.51.100.10")), ProblemCode.MALFORMED_REQUEST);
        assertThat(count("email_outbox")).isZero();
    }

    @Test
    void invalidAndUnreadableStartsCountAsAttempts() throws Exception {
        // AC-1.8: every registration attempt counts, whatever its outcome: 5 × 400, 4 × 400 malformed, 1 × 202.
        for (int i = 0; i < 5; i++) {
            assertThat(perform(register("{\"email\":\"not-an-email\"}", "192.0.2.13")).getStatus()).isEqualTo(400);
        }
        for (int i = 0; i < 4; i++) {
            assertThat(perform(register("{\"email\":", "192.0.2.13")).getStatus()).isEqualTo(400);
        }
        assertThat(perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.13")).getStatus()).isEqualTo(202);

        // The 11th attempt is throttled; the limit is checked before the body, also for an invalid one.
        for (String body : List.of("{\"email\":\"bob@example.com\"}", "{\"email\":\"not-an-email\"}", "{")) {
            MockHttpServletResponse throttled = perform(register(body, "192.0.2.13").header("X-Forwarded-For", "203.0.113.9"));
            expectProblem(throttled, ProblemCode.TOO_MANY_ATTEMPTS);
            assertThat(throttled.getHeader(HttpHeaders.RETRY_AFTER)).matches("[1-9][0-9]*");
        }
        // Only that client address is throttled.
        assertThat(perform(register("{\"email\":\"bob@example.com\"}", "192.0.2.14")).getStatus()).isEqualTo(202);
    }

    @Test
    void anAddressGetsAtMostFiveRequestsPerHourWhetherItHasAnAccountOrNot() throws Exception {
        jdbcTemplate.update("INSERT INTO users (email, password_hash, display_name, adult_confirmed_at, email_verified_at) "
                + "VALUES ('known@example.com', '{bcrypt}x', 'Known', now(), now())");
        for (String email : List.of("known@example.com", "unknown@example.com")) {
            for (int i = 0; i < 5; i++) {
                // A new client address each time: the limit belongs to the email address.
                assertThat(perform(register("{\"email\":\"" + email + "\"}", "198.18.0." + (i + 1))).getStatus()).isEqualTo(202);
            }
            MockHttpServletResponse throttled = perform(register("{\"email\":\"" + email.toUpperCase() + "\"}", "198.18.1.1"));
            expectProblem(throttled, ProblemCode.TOO_MANY_ATTEMPTS);
        }
    }

    @Test
    void aCsrfTokenIsRequiredAndCheckedBeforeCounting() throws Exception {
        for (String path : List.of(REGISTER, COMPLETE)) {
            expectProblem(perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"a@example.com\"}")),
                    ProblemCode.CSRF_TOKEN_INVALID);
            expectProblem(perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}").with(csrf.withWrongHeader())),
                    ProblemCode.CSRF_TOKEN_INVALID);
            expectProblem(perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}").cookie(csrf.cookie())),
                    ProblemCode.CSRF_TOKEN_INVALID);
        }
        assertThat(count("email_outbox")).isZero();
        assertThat(count("auth_throttle")).isZero();
    }

    // ------------------------------------------------------------------ completion

    @Test
    void completingCreatesAVerifiedPlayerWithItsWalletInOneTransactionAndNoSession() throws Exception {
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.20"));
        String token = flow.deliverToken("alice@example.com");
        Instant before = Instant.now();

        MockHttpServletResponse response = perform(complete(EmailFlow.completeBody(token, PASSWORD, "  Alice  ", true), "192.0.2.20"));

        assertThat(response.getStatus()).as(content(response)).isEqualTo(201);
        assertThat(CONTRACT.validateResponse(COMPLETE, "POST", 201, response.getContentType(), content(response))).isEmpty();
        assertThat(json(response).path("email").asText()).isEqualTo("alice@example.com");
        assertThat(content(response)).doesNotContain(PASSWORD, token, "{bcrypt}");
        // No session: only login signs in.
        assertThat(response.getHeaders(HttpHeaders.SET_COOKIE)).noneMatch(cookie -> cookie.startsWith("SESSION="));
        assertThat(count("spring_session")).isZero();

        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT * FROM users");
        UUID id = (UUID) row.get("id");
        assertThat(row).containsEntry("email", "alice@example.com").containsEntry("display_name", "Alice")
                .containsEntry("role", "PLAYER").containsEntry("status", "ACTIVE").containsEntry("last_login_at", null);
        assertThat(((java.sql.Timestamp) row.get("email_verified_at")).toInstant()).isAfter(before.minusSeconds(1));
        assertThat(((java.sql.Timestamp) row.get("adult_confirmed_at")).toInstant()).isAfter(before.minusSeconds(1));
        String hash = (String) row.get("password_hash");
        assertThat(hash).startsWith("{bcrypt}$2a$12$");
        assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
        assertThat(events.stream(UserRegistered.class)).containsExactly(new UserRegistered(id));
        // W3-05: one wallet with the starting balance, written in the same transaction as the account.
        assertThat(walletRows()).isEqualTo("1 wallets, 1 entries");
        assertThat(jdbcTemplate.queryForList("""
                SELECT xmin::text FROM users WHERE id = ?
                UNION SELECT xmin::text FROM wallets WHERE user_id = ?
                UNION SELECT t.xmin::text FROM wallet_transactions t JOIN wallets w ON w.id = t.wallet_id WHERE w.user_id = ?""",
                String.class, id, id, id)).hasSize(1);
        assertThat(jdbcTemplate.queryForObject("SELECT consumed_at IS NOT NULL FROM email_verification_tokens", Boolean.class)).isTrue();

        // Signing in works, and the session reads exactly this wallet.
        MockHttpServletResponse login = perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"alice@example.com\",\"password\":\"" + PASSWORD + "\"}").with(csrf).with(ip("192.0.2.20")));
        assertThat(login.getStatus()).as(content(login)).isEqualTo(200);
        MockHttpServletResponse wallet = perform(get("/api/v1/wallet").cookie(login.getCookie("SESSION")));
        assertThat(json(wallet).path("balance").asLong()).isEqualTo(1000);
    }

    @Test
    void aUsedLinkCannotBeUsedAgainAndNeverSignsIn() throws Exception {
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.21"));
        String token = flow.deliverToken("alice@example.com");
        assertThat(perform(complete(EmailFlow.completeBody(token, PASSWORD, "Alice", true), "192.0.2.21")).getStatus()).isEqualTo(201);

        MockHttpServletResponse again = perform(complete(EmailFlow.completeBody(token, "another-password-4711", "Mallory", true),
                "192.0.2.21"));

        expectProblem(again, ProblemCode.VERIFICATION_LINK_USED);
        assertThat(again.getHeaders(HttpHeaders.SET_COOKIE)).noneMatch(cookie -> cookie.startsWith("SESSION="));
        assertThat(jdbcTemplate.queryForList("SELECT display_name FROM users", String.class)).containsExactly("Alice");
        assertThat(count("spring_session")).isZero();
    }

    @Test
    void usingOneLinkOfAnAddressInvalidatesItsOtherLinks() throws Exception {
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.22"));
        String first = flow.deliverToken("alice@example.com");
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.22"));
        String second = flow.deliverToken("alice@example.com");
        assertThat(second).isNotEqualTo(first);

        // A newer request did not invalidate the earlier, delivered link.
        assertThat(perform(complete(EmailFlow.completeBody(first, PASSWORD, "Alice", true), "192.0.2.22")).getStatus()).isEqualTo(201);

        expectProblem(perform(complete(EmailFlow.completeBody(second, PASSWORD, "Alice", true), "192.0.2.22")),
                ProblemCode.VERIFICATION_LINK_USED);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM email_verification_tokens WHERE consumed_at IS NULL",
                Integer.class)).isZero();
    }

    @Test
    void unknownExpiredAndOtherPurposeLinksAreInvalid() throws Exception {
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.23"));
        String token = flow.deliverToken("alice@example.com");
        String unknown = "A".repeat(43);

        expectProblem(perform(complete(EmailFlow.completeBody(unknown, PASSWORD, "Alice", true), "192.0.2.23")),
                ProblemCode.VERIFICATION_LINK_INVALID);
        jdbcTemplate.update("UPDATE email_verification_tokens SET created_at = now() - interval '2 days', "
                + "expires_at = now() - interval '1 second'");
        expectProblem(perform(complete(EmailFlow.completeBody(token, PASSWORD, "Alice", true), "192.0.2.23")),
                ProblemCode.VERIFICATION_LINK_INVALID);
        // A malformed token is a validation error, checked before any lookup.
        MockHttpServletResponse malformed = perform(complete(EmailFlow.completeBody("short", PASSWORD, "Alice", true), "192.0.2.23"));
        expectProblem(malformed, ProblemCode.VALIDATION_FAILED);
        assertThat(errors(malformed)).containsExactly("token: must be a link token");
        assertThat(count("users")).isZero();
    }

    @Test
    void aRegistrationLinkCanBeCheckedWithoutUsingItCreatingAnAccountOrSigningIn() throws Exception {
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.31"));
        String token = flow.deliverToken("alice@example.com");

        for (int check = 1; check <= 2; check++) {
            MockHttpServletResponse checked = flow.check(EmailFlow.CHECK_REGISTRATION, token, "192.0.2.31");
            assertThat(checked.getStatus()).as(content(checked)).isEqualTo(204);
            assertThat(checked.getHeaders(HttpHeaders.SET_COOKIE)).noneMatch(cookie -> cookie.startsWith("SESSION="));
        }

        // Read-only: no account, no session, the link is not used up and still completes the registration.
        assertThat(count("users")).isZero();
        assertThat(count("spring_session")).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM email_verification_tokens WHERE consumed_at IS NULL",
                Integer.class)).isOne();
        assertThat(perform(complete(EmailFlow.completeBody(token, PASSWORD, "Alice", true), "192.0.2.31")).getStatus()).isEqualTo(201);
    }

    @Test
    void aCheckReportsUsedSupersededUnknownExpiredAndMalformedLinksLikeACompletion() throws Exception {
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.32"));
        String first = flow.deliverToken("alice@example.com");
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.32"));
        String second = flow.deliverToken("alice@example.com");
        perform(register("{\"email\":\"bob@example.com\"}", "192.0.2.32"));
        String expired = flow.deliverToken("bob@example.com");
        assertThat(perform(complete(EmailFlow.completeBody(first, PASSWORD, "Alice", true), "192.0.2.32")).getStatus()).isEqualTo(201);
        jdbcTemplate.update("UPDATE email_verification_tokens SET created_at = now() - interval '2 days', "
                + "expires_at = now() - interval '1 second' WHERE email = 'bob@example.com'");

        // The used link and the other link of the same address: both used up by the completion.
        expectProblem(flow.check(EmailFlow.CHECK_REGISTRATION, first, "192.0.2.32"), ProblemCode.VERIFICATION_LINK_USED);
        expectProblem(flow.check(EmailFlow.CHECK_REGISTRATION, second, "192.0.2.32"), ProblemCode.VERIFICATION_LINK_USED);
        expectProblem(flow.check(EmailFlow.CHECK_REGISTRATION, "A".repeat(43), "192.0.2.32"), ProblemCode.VERIFICATION_LINK_INVALID);
        expectProblem(flow.check(EmailFlow.CHECK_REGISTRATION, expired, "192.0.2.32"), ProblemCode.VERIFICATION_LINK_INVALID);
        MockHttpServletResponse malformed = flow.check(EmailFlow.CHECK_REGISTRATION, "short", "192.0.2.32");
        expectProblem(malformed, ProblemCode.VALIDATION_FAILED);
        assertThat(errors(malformed)).containsExactly("token: must be a link token");
        // Nothing changed: one account, the expired link not consumed.
        assertThat(jdbcTemplate.queryForList("SELECT display_name FROM users", String.class)).containsExactly("Alice");
        assertThat(jdbcTemplate.queryForObject("SELECT consumed_at IS NULL FROM email_verification_tokens WHERE email = 'bob@example.com'",
                Boolean.class)).isTrue();
    }

    @Test
    void aLinkWhoseAddressGotAnAccountMeanwhileIsReportedAsUsedWithoutConsumingIt() throws Exception {
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.33"));
        String token = flow.deliverToken("alice@example.com");
        new TestAccounts(jdbcTemplate, passwordEncoder).active("alice@example.com", PASSWORD);

        expectProblem(flow.check(EmailFlow.CHECK_REGISTRATION, token, "192.0.2.33"), ProblemCode.VERIFICATION_LINK_USED);
        // Only the completion consumes links; the check leaves the row as it is.
        assertThat(jdbcTemplate.queryForObject("SELECT consumed_at IS NULL FROM email_verification_tokens", Boolean.class)).isTrue();
    }

    @Test
    void checksCountTowardsTheLinkUseLimitOfTheClient() throws Exception {
        String unknown = "B".repeat(43);
        for (int check = 1; check <= 30; check++) {
            expectProblem(flow.check(EmailFlow.CHECK_REGISTRATION, unknown, "192.0.2.34"), ProblemCode.VERIFICATION_LINK_INVALID);
        }

        expectProblem(flow.check(EmailFlow.CHECK_REGISTRATION, unknown, "192.0.2.34"), ProblemCode.TOO_MANY_ATTEMPTS);
        // The same limit as completions: the completion is blocked too, another client is not.
        expectProblem(perform(complete(EmailFlow.completeBody(unknown, PASSWORD, "Alice", true), "192.0.2.34")),
                ProblemCode.TOO_MANY_ATTEMPTS);
        expectProblem(flow.check(EmailFlow.CHECK_REGISTRATION, unknown, "192.0.2.35"), ProblemCode.VERIFICATION_LINK_INVALID);
    }

    @Test
    void invalidCompletionsReportAllFieldErrorsAndKeepTheLink() throws Exception {
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.24"));
        String token = flow.deliverToken("alice@example.com");
        record Case(String body, String... errors) {
        }
        List<Case> cases = List.of(
                new Case("{}", "adultConfirmed: must be true", "displayName: must not be blank", "password: must not be null",
                        "privacyAcknowledged: must be true", "termsAccepted: must be true", "token: must not be null"),
                new Case(EmailFlow.completeBody(token, PASSWORD, "Al", true), "displayName: must be 3 to 30 characters long"),
                new Case(EmailFlow.completeBody(token, PASSWORD, "Ali\\u0007ce", true), "displayName: must not contain control characters"),
                new Case(EmailFlow.completeBody(token, PASSWORD, "Alice", false), "adultConfirmed: must be true"),
                new Case(EmailFlow.completeBody(token, "short-pass1", "Alice", true), "password: must be at least 12 characters long"),
                new Case(EmailFlow.completeBody(token, "ä".repeat(37), "Alice", true), "password: must be at most 72 bytes long in UTF-8"),
                new Case(EmailFlow.completeBody(token, "Password1234", "Alice", true), "password: must not be a commonly used password"),
                new Case(EmailFlow.completeBody(token, "Alice Wonderland", "alice wonderland", true),
                        "password: must not equal the display name"),
                // Checked by the service against the address of the link.
                new Case(EmailFlow.completeBody(token, "ALICE@example.com", "Alice", true), "password: must not equal the email"));

        for (Case invalid : cases) {
            MockHttpServletResponse response = perform(complete(invalid.body(), "192.0.2.24"));
            expectProblem(response, ProblemCode.VALIDATION_FAILED);
            assertThat(errors(response)).as(invalid.body()).containsExactly(invalid.errors());
            assertThat(content(response)).doesNotContain(PASSWORD, "short-pass1", "Password1234", "Wonderland", token);
        }
        assertThat(count("users")).isZero();
        // The link still works.
        assertThat(perform(complete(EmailFlow.completeBody(token, PASSWORD, "Alice", true), "192.0.2.24")).getStatus()).isEqualTo(201);
    }

    @Test
    void extraPropertiesSuchAsTheRoleOrTheEmailAreIgnored() throws Exception {
        perform(register("{\"email\":\"mallory@example.com\"}", "192.0.2.25"));
        String token = flow.deliverToken("mallory@example.com");

        MockHttpServletResponse response = perform(complete("""
                {"token":"%s","password":"%s","displayName":"Mallory","adultConfirmed":true,"termsAccepted":true,"privacyAcknowledged":true,
                 "email":"victim@example.com","role":"ADMIN","status":"DISABLED"}""".formatted(token, PASSWORD), "192.0.2.25"));

        assertThat(response.getStatus()).as(content(response)).isEqualTo(201);
        assertThat(jdbcTemplate.queryForMap("SELECT email, role, status FROM users")).containsEntry("email", "mallory@example.com")
                .containsEntry("role", "PLAYER").containsEntry("status", "ACTIVE");
    }

    @Test
    void aWalletFailureRollsTheCompletionBackAndKeepsTheLink() throws Exception {
        perform(register("{\"email\":\"doomed@example.com\"}", "192.0.2.26"));
        String token = flow.deliverToken("doomed@example.com");
        List<String> insideTheTransaction = new ArrayList<>();
        doAnswer(invocation -> {
            invocation.callRealMethod();
            insideTheTransaction.add(count("users") + " users, " + walletRows());
            throw new IllegalStateException("simulated failure after the starting entry");
        }).when(walletService).openWallet(any());

        MockHttpServletResponse response = perform(complete(EmailFlow.completeBody(token, PASSWORD, "Doomed", true), "192.0.2.26"));

        expectProblem(response, ProblemCode.INTERNAL_ERROR);
        assertThat(insideTheTransaction).containsExactly("1 users, 1 wallets, 1 entries");
        assertThat(count("users")).isZero();
        assertThat(walletRows()).isEqualTo("0 wallets, 0 entries");
        assertThat(jdbcTemplate.queryForObject("SELECT consumed_at IS NULL FROM email_verification_tokens", Boolean.class)).isTrue();
    }

    @Test
    void concurrentUsesOfALinkCreateExactlyOneAccount() throws Exception {
        perform(register("{\"email\":\"race@example.com\"}", "192.0.2.27"));
        String token = flow.deliverToken("race@example.com");

        List<Integer> statuses = Concurrency.runTogether(8,
                () -> perform(complete(EmailFlow.completeBody(token, PASSWORD, "Racer", true), "192.0.2.27")).getStatus());

        assertThat(statuses).containsOnly(201, 409).filteredOn(status -> status == 201).hasSize(1);
        assertThat(count("users")).isOne();
        assertThat(walletRows()).isEqualTo("1 wallets, 1 entries");
    }

    @Test
    void concurrentUsesOfSiblingLinksCreateExactlyOneAccount() throws Exception {
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            perform(register("{\"email\":\"twins@example.com\"}", "192.0.2.28"));
            tokens.add(flow.deliverToken("twins@example.com"));
        }

        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();
        List<Integer> statuses = Concurrency.runTogether(tokens.size(), () -> {
            int index = next.getAndIncrement();
            return perform(complete(EmailFlow.completeBody(tokens.get(index), PASSWORD, "Twin " + index, true), "192.0.2.28")).getStatus();
        });

        assertThat(statuses).containsOnly(201, 409).filteredOn(status -> status == 201).hasSize(1);
        assertThat(count("users")).isOne();
        assertThat(walletRows()).isEqualTo("1 wallets, 1 entries");
    }

    @Test
    void passwordsAtTheLimitsAreAccepted() throws Exception {
        List<String> passwords = List.of("x7Kq-vN2r-Pz", "ä".repeat(36), "😀".repeat(12));
        for (int i = 0; i < passwords.size(); i++) {
            String email = "user" + i + "@example.com";
            perform(register("{\"email\":\"" + email + "\"}", "192.0.2.29"));
            MockHttpServletResponse response = perform(complete(EmailFlow.completeBody(flow.deliverToken(email), passwords.get(i),
                    "User " + i, true), "192.0.2.29"));
            assertThat(response.getStatus()).as(content(response)).isEqualTo(201);
            assertThat(passwordEncoder.matches(passwords.get(i),
                    jdbcTemplate.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, email))).isTrue();
        }
    }

    @Test
    void linkUsesAreThrottledPerClientAddress() throws Exception {
        for (int i = 0; i < 30; i++) {
            assertThat(perform(complete(EmailFlow.completeBody("B".repeat(43), PASSWORD, "Alice", true), "192.0.2.30")).getStatus())
                    .isEqualTo(400);
        }

        expectProblem(perform(complete(EmailFlow.completeBody("B".repeat(43), PASSWORD, "Alice", true), "192.0.2.30")),
                ProblemCode.TOO_MANY_ATTEMPTS);
    }

    @Test
    void theCompleteSpaFlowWorksOverHttpWithRealCookies() throws Exception {
        CookieManager browser = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        try (HttpClient client = HttpClient.newBuilder().cookieHandler(browser).build()) {
            assertThat(send(client, "GET", "/api/v1/auth/csrf", null, null).statusCode()).isEqualTo(204);
            String token = cookie(browser, "XSRF-TOKEN");

            HttpResponse<String> started = send(client, "POST", REGISTER, token, "{\"email\":\"alice@example.com\"}");
            assertThat(started.statusCode()).as(started.body()).isEqualTo(202);
            HttpResponse<String> completed = send(client, "POST", COMPLETE, token,
                    EmailFlow.completeBody(flow.deliverToken("alice@example.com"), PASSWORD, "Alice", true));
            assertThat(completed.statusCode()).as(completed.body()).isEqualTo(201);
            // Still anonymous: no session cookie, and the anonymous token stays usable for the login.
            assertThat(cookie(browser, "SESSION")).isNull();

            HttpResponse<String> login = send(client, "POST", "/api/v1/auth/login", cookie(browser, "XSRF-TOKEN"),
                    "{\"email\":\"alice@example.com\",\"password\":\"" + PASSWORD + "\"}");
            assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
            assertThat(cookie(browser, "SESSION")).isNotNull();
        }
    }

    @Test
    void otherMethodsAreNotAllowed() throws Exception {
        expectProblem(perform(get(REGISTER)), ProblemCode.METHOD_NOT_ALLOWED);
        expectProblem(perform(get(COMPLETE)), ProblemCode.METHOD_NOT_ALLOWED);
    }

    @Test
    void passwordsAndTokensNeverAppearInTheLog(CapturedOutput output) throws Exception {
        String rejected = "leaked-password-0815-but-equals@example.com";
        perform(register("{\"email\":\"alice@example.com\"}", "192.0.2.31"));
        String token = flow.deliverToken("alice@example.com");
        perform(complete(EmailFlow.completeBody(token, rejected, "Alice", true), "192.0.2.31"));
        perform(complete(EmailFlow.completeBody(token, PASSWORD, "Alice", true), "192.0.2.31"));
        perform(complete(EmailFlow.completeBody(token, PASSWORD, "Alice", true), "192.0.2.31"));

        assertThat(output.getAll()).doesNotContain(PASSWORD, rejected, "{bcrypt}", token, "alice@example.com");
    }

    // ------------------------------------------------------------------ helpers

    /** A player registered through the whole flow; returns its id. */
    private UUID flowPlayer(String email) throws Exception {
        flow.registerPlayer(email, PASSWORD, "Active", "198.51.100.200");
        return jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = ?", UUID.class, email);
    }

    private HttpResponse<String> send(HttpClient client, String method, String path, String csrfToken, String json)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        if (json != null) {
            request.header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
        }
        if (csrfToken != null) {
            request.header(RealCsrfToken.HEADER, csrfToken);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static String cookie(CookieManager browser, String name) {
        return browser.getCookieStore().getCookies().stream()
                .filter(cookie -> cookie.getName().equals(name))
                .map(HttpCookie::getValue)
                .findFirst()
                .orElse(null);
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private String walletRows() {
        return jdbcTemplate.queryForObject("""
                SELECT (SELECT count(*) FROM wallets) || ' wallets, ' || (SELECT count(*) FROM wallet_transactions) || ' entries'""",
                String.class);
    }

    private MockHttpServletRequestBuilder register(String body, String clientIp) {
        return post(REGISTER).contentType(MediaType.APPLICATION_JSON).content(body).with(csrf).with(ip(clientIp));
    }

    private MockHttpServletRequestBuilder complete(String body, String clientIp) {
        return post(COMPLETE).contentType(MediaType.APPLICATION_JSON).content(body).with(csrf).with(ip(clientIp));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor ip(String clientIp) {
        return request -> {
            request.setRemoteAddr(clientIp);
            return request;
        };
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private static String content(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return Json31.mapper().readTree(content(response));
    }

    private static List<String> errors(MockHttpServletResponse response) throws Exception {
        List<String> errors = new ArrayList<>();
        json(response).path("errors").forEach(error -> errors.add(error.path("field").asText() + ": " + error.path("message").asText()));
        return errors;
    }

    /** Status and code, Problem Details per contract, {@code no-store}. */
    private static void expectProblem(MockHttpServletResponse response, ProblemCode code) throws Exception {
        String body = content(response);
        assertThat(response.getStatus()).as(body).isEqualTo(code.status().value());
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
        assertThat(CONTRACT.validateSchema("ProblemDetail", body)).as(body).isEmpty();
        assertThat(json(response).path("code").asText()).isEqualTo(code.name());
        assertThat(body).doesNotContain("Exception", "org.springframework", "com.casino", "uq_users_email", "SQL");
    }
}
