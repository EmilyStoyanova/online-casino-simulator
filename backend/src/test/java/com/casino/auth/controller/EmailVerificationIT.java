package com.casino.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.casino.Concurrency;
import com.casino.EmailFlow;
import com.casino.RealCsrfToken;
import com.casino.RecordingEmailSender;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.auth.service.EmailOutboxWorker;
import com.casino.auth.service.SessionSignInService;
import com.casino.common.email.service.EmailSender;
import com.casino.common.exception.ProblemCode;
import com.casino.user.dto.EmailVerificationResult;
import com.casino.user.service.UserAccountService;
import com.casino.wallet.service.WalletService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.core.util.Json31;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Email verification of accounts that existed before it (V11 migration policy), the login rule, resend,
 * legacy sessions, the administrator exemption and disabled accounts. Emails go to the in-memory
 * {@link RecordingEmailSender}; the outbox worker is run explicitly.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class EmailVerificationIT {

    private static final String PASSWORD = "correct-horse-battery-9b2e";
    private static final String LOGIN = "/api/v1/auth/login";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TestDatabase testDatabase;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EmailOutboxWorker worker;

    @Autowired
    private RecordingEmailSender mail;

    @Autowired
    private WalletService walletService;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private UserAccountService userAccounts;

    private TestAccounts accounts;
    private EmailFlow flow;

    @BeforeEach
    void setUp() {
        accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        flow = new EmailFlow(mockMvc, worker, mail);
        mail.reset();
    }

    @AfterEach
    void deleteRows() {
        testDatabase.reset();
    }

    @Test
    void testsCanNeverSendRealEmails() {
        // Even with real credentials in a developer's .env, every test context uses the recorder.
        assertThat(context.getBeansOfType(EmailSender.class).values()).singleElement().isInstanceOf(RecordingEmailSender.class);
        assertThat(context.getEnvironment().getProperty("app.email.brevo.api-key")).isEmpty();
        assertThat(context.getEnvironment().getProperty("app.email.brevo.base-url")).startsWith("https://127.0.0.1");
    }

    @Test
    void anUnverifiedPlayerGets403OnlyWithTheRightPasswordAndNoSession() throws Exception {
        accounts.unverified("legacy@example.com", PASSWORD);

        MockHttpServletResponse right = login("legacy@example.com", PASSWORD, "192.0.2.40");
        MockHttpServletResponse wrong = login("legacy@example.com", "wrong-password-1234", "192.0.2.40");

        expectProblem(right, ProblemCode.EMAIL_NOT_VERIFIED);
        assertThat(right.getCookie("SESSION")).isNull();
        assertThat(count("spring_session")).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT last_login_at FROM users", Instant.class)).isNull();
        // A wrong password is the usual 401: the 403 never reveals more than a successful login would.
        expectProblem(wrong, ProblemCode.INVALID_CREDENTIALS);
    }

    @Test
    void aDisabledUnverifiedAccountStillGetsTheGeneric401() throws Exception {
        accounts.unverified("disabled@example.com", PASSWORD);
        jdbcTemplate.update("UPDATE users SET status = 'DISABLED'");

        expectProblem(login("disabled@example.com", PASSWORD, "192.0.2.41"), ProblemCode.INVALID_CREDENTIALS);
    }

    @Test
    void theBootstrapAdministratorIsExemptFromVerification() throws Exception {
        UUID admin = accounts.unverified("admin@example.com", PASSWORD);
        jdbcTemplate.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin);

        MockHttpServletResponse response = login("admin@example.com", PASSWORD, "192.0.2.42");

        assertThat(response.getStatus()).as(content(response)).isEqualTo(200);
        // Not verified by the exemption: the data stays honest.
        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at FROM users", Instant.class)).isNull();
        // An administrator never receives a verification link.
        flow.resend("admin@example.com", "192.0.2.42");
        worker.processDueEmails();
        assertThat(mail.messages()).isEmpty();
    }

    @Test
    void anExistingPlayerVerifiesWithTheCurrentPasswordThenSignsIn() throws Exception {
        UUID id = accounts.activePlayerWithWallet("legacy@example.com", PASSWORD, walletService);
        jdbcTemplate.update("UPDATE users SET email_verified_at = NULL");
        Long balanceBefore = jdbcTemplate.queryForObject("SELECT balance FROM wallets", Long.class);

        assertThat(flow.resend("legacy@example.com", "192.0.2.43").getStatus()).isEqualTo(202);
        String token = flow.deliverToken("legacy@example.com");
        assertThat(mail.messagesTo("legacy@example.com").getLast().textContent())
                .contains("https://casino.test/verify-email#token=" + token);

        // A wrong password does not use up the link and counts as a failed login.
        expectProblem(flow.confirm(token, "wrong-password-1234", "192.0.2.43"), ProblemCode.INVALID_CREDENTIALS);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM auth_throttle WHERE throttle_key LIKE 'LOGIN_ACCOUNT_IP:%'",
                Integer.class)).isOne();

        MockHttpServletResponse confirmed = flow.confirm(token, PASSWORD, "192.0.2.43");

        assertThat(confirmed.getStatus()).as(content(confirmed)).isEqualTo(204);
        // No session from a link.
        assertThat(confirmed.getCookie("SESSION")).isNull();
        assertThat(count("spring_session")).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at IS NOT NULL FROM users WHERE id = ?", Boolean.class, id))
                .isTrue();
        // Credentials and wallet unchanged.
        assertThat(passwordEncoder.matches(PASSWORD,
                jdbcTemplate.queryForObject("SELECT password_hash FROM users", String.class))).isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT balance FROM wallets", Long.class)).isEqualTo(balanceBefore);

        MockHttpServletResponse signedIn = login("legacy@example.com", PASSWORD, "192.0.2.43");
        assertThat(signedIn.getStatus()).as(content(signedIn)).isEqualTo(200);
        assertThat(mockMvc.perform(get("/api/v1/wallet").cookie(signedIn.getCookie("SESSION"))).andReturn().getResponse().getStatus())
                .isEqualTo(200);

        // The used link answers "already used" and never signs in, also with the right password.
        MockHttpServletResponse again = flow.confirm(token, PASSWORD, "192.0.2.43");
        expectProblem(again, ProblemCode.VERIFICATION_LINK_USED);
        assertThat(again.getCookie("SESSION")).isNull();
    }

    @Test
    void someoneWhoDoesNotKnowThePasswordCannotVerifyTheAccount() throws Exception {
        // An account from before V11 whose password the address owner may not know.
        accounts.unverified("victim@example.com", PASSWORD);
        flow.resend("victim@example.com", "192.0.2.44");
        String token = flow.deliverToken("victim@example.com");

        for (int i = 0; i < 5; i++) {
            expectProblem(flow.confirm(token, "guess-number-" + i + "-x", "192.0.2.44"), ProblemCode.INVALID_CREDENTIALS);
        }
        // The login limits apply: the account and address are blocked before the password is checked.
        expectProblem(flow.confirm(token, PASSWORD, "192.0.2.44"), ProblemCode.TOO_MANY_ATTEMPTS);
        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at FROM users", Instant.class)).isNull();
    }

    @Test
    void verificationLinksDoNotCompleteRegistrationsAndViceVersa() throws Exception {
        accounts.unverified("legacy@example.com", PASSWORD);
        flow.resend("legacy@example.com", "192.0.2.45");
        String verification = flow.deliverToken("legacy@example.com");
        flow.register("new@example.com", "192.0.2.45");
        String registration = flow.deliverToken("new@example.com");

        expectProblem(flow.complete(verification, PASSWORD, "Mallory", "192.0.2.45"), ProblemCode.VERIFICATION_LINK_INVALID);
        expectProblem(flow.confirm(registration, PASSWORD, "192.0.2.45"), ProblemCode.VERIFICATION_LINK_INVALID);
        assertThat(count("users")).isOne();
    }

    @Test
    void aVerificationLinkCanBeCheckedWithoutThePasswordAndWithoutUsingIt() throws Exception {
        accounts.unverified("legacy@example.com", PASSWORD);
        flow.resend("legacy@example.com", "192.0.2.51");
        String token = flow.deliverToken("legacy@example.com");

        for (int check = 1; check <= 2; check++) {
            MockHttpServletResponse checked = flow.check(EmailFlow.CHECK_VERIFICATION, token, "192.0.2.51");
            assertThat(checked.getStatus()).as(checked.getContentAsString()).isEqualTo(204);
            assertThat(checked.getHeaders(HttpHeaders.SET_COOKIE)).noneMatch(cookie -> cookie.startsWith("SESSION="));
        }

        // Read-only: not verified, the link not used up, no session; the confirmation still works.
        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at FROM users", Instant.class)).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT consumed_at IS NULL FROM email_verification_tokens", Boolean.class)).isTrue();
        assertThat(count("spring_session")).isZero();
        assertThat(flow.confirm(token, PASSWORD, "192.0.2.51").getStatus()).isEqualTo(204);

        expectProblem(flow.check(EmailFlow.CHECK_VERIFICATION, token, "192.0.2.51"), ProblemCode.VERIFICATION_LINK_USED);
    }

    @Test
    void aCheckReportsOtherPurposeDisabledAndUnknownLinksAsInvalidAndCountsNoFailedLogin() throws Exception {
        accounts.unverified("legacy@example.com", PASSWORD);
        flow.resend("legacy@example.com", "192.0.2.52");
        String verification = flow.deliverToken("legacy@example.com");
        flow.register("new@example.com", "192.0.2.52");
        String registration = flow.deliverToken("new@example.com");

        expectProblem(flow.check(EmailFlow.CHECK_VERIFICATION, registration, "192.0.2.52"), ProblemCode.VERIFICATION_LINK_INVALID);
        expectProblem(flow.check(EmailFlow.CHECK_REGISTRATION, verification, "192.0.2.52"), ProblemCode.VERIFICATION_LINK_INVALID);
        expectProblem(flow.check(EmailFlow.CHECK_VERIFICATION, "C".repeat(43), "192.0.2.52"), ProblemCode.VERIFICATION_LINK_INVALID);
        for (int check = 1; check <= 6; check++) {
            assertThat(flow.check(EmailFlow.CHECK_VERIFICATION, verification, "192.0.2.52").getStatus()).isEqualTo(204);
        }
        jdbcTemplate.update("UPDATE users SET status = 'DISABLED' WHERE email = 'legacy@example.com'");
        expectProblem(flow.check(EmailFlow.CHECK_VERIFICATION, verification, "192.0.2.52"), ProblemCode.VERIFICATION_LINK_INVALID);

        // Checks never count as failed logins (5 per account and client): nothing is throttled for the account.
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM auth_throttle WHERE throttle_key LIKE 'LOGIN%'", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT consumed_at IS NULL FROM email_verification_tokens WHERE purpose = 'VERIFICATION'",
                Boolean.class)).isTrue();
    }

    @Test
    void aDisabledAccountCannotBeVerifiedThroughItsLink() throws Exception {
        accounts.unverified("legacy@example.com", PASSWORD);
        flow.resend("legacy@example.com", "192.0.2.46");
        String token = flow.deliverToken("legacy@example.com");
        jdbcTemplate.update("UPDATE users SET status = 'DISABLED'");

        expectProblem(flow.confirm(token, PASSWORD, "192.0.2.46"), ProblemCode.VERIFICATION_LINK_INVALID);
        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at FROM users", Instant.class)).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT consumed_at IS NULL FROM email_verification_tokens", Boolean.class)).isTrue();
    }

    @Test
    void theLockedVerificationRechecksStatusRoleAddressAndPasswordHash() throws Exception {
        UUID id = accounts.unverified("legacy@example.com", PASSWORD);
        String checkedHash = jdbcTemplate.queryForObject("SELECT password_hash FROM users", String.class);
        // The service checks the password first and then verifies under the row lock with the hash it checked:
        // a change that committed in between is detected and nothing is verified.
        jdbcTemplate.update("UPDATE users SET password_hash = ? WHERE id = ?", passwordEncoder.encode("another-password-5678"), id);
        assertThat(userAccounts.verifyEmail(id, "legacy@example.com", checkedHash)).isEqualTo(EmailVerificationResult.CREDENTIALS_CHANGED);
        String currentHash = jdbcTemplate.queryForObject("SELECT password_hash FROM users", String.class);
        assertThat(userAccounts.verifyEmail(id, "other@example.com", currentHash)).isEqualTo(EmailVerificationResult.NOT_ELIGIBLE);
        jdbcTemplate.update("UPDATE users SET status = 'DISABLED'");
        assertThat(userAccounts.verifyEmail(id, "legacy@example.com", currentHash)).isEqualTo(EmailVerificationResult.NOT_ELIGIBLE);
        jdbcTemplate.update("UPDATE users SET status = 'ACTIVE', role = 'ADMIN'");
        assertThat(userAccounts.verifyEmail(id, "legacy@example.com", currentHash)).isEqualTo(EmailVerificationResult.NOT_ELIGIBLE);
        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at FROM users", Instant.class)).isNull();
        long version = jdbcTemplate.queryForObject("SELECT version FROM users", Long.class);

        jdbcTemplate.update("UPDATE users SET role = 'PLAYER'");
        assertThat(userAccounts.verifyEmail(id, "legacy@example.com", currentHash)).isEqualTo(EmailVerificationResult.VERIFIED);
        assertThat(userAccounts.verifyEmail(id, "legacy@example.com", currentHash)).isEqualTo(EmailVerificationResult.ALREADY_VERIFIED);
        // Like last_login_at, the verification does not count as a profile change (optimistic locking).
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM users", Long.class)).isEqualTo(version);
    }

    @Test
    void aWrongPasswordForAChangedAccountNeverVerifiesIt() throws Exception {
        UUID id = accounts.unverified("legacy@example.com", PASSWORD);
        flow.resend("legacy@example.com", "192.0.2.47");
        String token = flow.deliverToken("legacy@example.com");
        jdbcTemplate.update("UPDATE users SET password_hash = ? WHERE id = ?", passwordEncoder.encode("another-password-5678"), id);

        expectProblem(flow.confirm(token, PASSWORD, "192.0.2.47"), ProblemCode.INVALID_CREDENTIALS);
        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at FROM users", Instant.class)).isNull();
    }

    @Test
    void concurrentConfirmationsVerifyOnceAndNeverCreateASession() throws Exception {
        accounts.unverified("legacy@example.com", PASSWORD);
        flow.resend("legacy@example.com", "192.0.2.48");
        String token = flow.deliverToken("legacy@example.com");

        List<Integer> statuses = Concurrency.runTogether(6, () -> flow.confirm(token, PASSWORD, "192.0.2.48").getStatus());

        assertThat(statuses).containsOnly(204, 409).filteredOn(status -> status == 204).hasSize(1);
        assertThat(count("spring_session")).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM email_verification_tokens WHERE consumed_at IS NULL",
                Integer.class)).isZero();
    }

    @Test
    void resendAnswersTheSameForEveryAddressAndSendsOnlyWhatIsNeeded() throws Exception {
        accounts.unverified("legacy@example.com", PASSWORD);
        accounts.active("verified@example.com", PASSWORD);
        accounts.disabled("disabled@example.com", PASSWORD);

        List<MockHttpServletResponse> responses = new java.util.ArrayList<>();
        for (String email : List.of("legacy@example.com", "verified@example.com", "disabled@example.com", "nobody@example.com")) {
            responses.add(flow.resend(email, "192.0.2.49"));
        }
        for (MockHttpServletResponse response : responses) {
            assertThat(response.getStatus()).isEqualTo(202);
            assertThat(content(response)).isEmpty();
            assertThat(response.getHeaderNames()).isEqualTo(responses.getFirst().getHeaderNames());
        }
        worker.processDueEmails();

        assertThat(mail.messagesTo("legacy@example.com")).singleElement()
                .satisfies(message -> assertThat(message.tag()).isEqualTo("verification-link"));
        assertThat(mail.messagesTo("nobody@example.com")).singleElement()
                .satisfies(message -> assertThat(message.tag()).isEqualTo("registration-link"));
        assertThat(mail.messagesTo("verified@example.com")).isEmpty();
        assertThat(mail.messagesTo("disabled@example.com")).isEmpty();
    }

    @Test
    void resendIsThrottledPerAddressForEveryAddressAndPerClient() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(flow.resend("nobody@example.com", "198.18.2." + (i + 1)).getStatus()).isEqualTo(202);
        }
        expectProblem(flow.resend("nobody@example.com", "198.18.3.1"), ProblemCode.TOO_MANY_ATTEMPTS);

        for (int i = 0; i < 20; i++) {
            assertThat(flow.resend("user" + i + "@example.com", "198.18.4.1").getStatus()).isEqualTo(202);
        }
        expectProblem(flow.resend("other@example.com", "198.18.4.1"), ProblemCode.TOO_MANY_ATTEMPTS);
    }

    @Test
    void sessionsFromBeforeEmailVerificationEndForPlayersButNotForAdministrators() throws Exception {
        UUID player = accounts.active("player@example.com", PASSWORD);
        UUID admin = accounts.activeAdministrator("admin@example.com", PASSWORD);
        Cookie playerSession = login("player@example.com", PASSWORD, "192.0.2.50").getCookie("SESSION");
        Cookie adminSession = login("admin@example.com", PASSWORD, "192.0.2.50").getCookie("SESSION");
        // A session created by the login of an older version: without the marker attribute.
        jdbcTemplate.update("DELETE FROM spring_session_attributes WHERE attribute_name = ?",
                SessionSignInService.EMAIL_VERIFICATION_ENFORCED);

        expectProblem(mockMvc.perform(get("/api/v1/users/me").cookie(playerSession)).andReturn().getResponse(),
                ProblemCode.SESSION_EXPIRED);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM spring_session WHERE principal_name = ?", Integer.class,
                player.toString())).isZero();
        MockHttpServletResponse adminProfile = mockMvc.perform(get("/api/v1/users/me").cookie(adminSession)).andReturn().getResponse();
        assertThat(adminProfile.getStatus()).as(content(adminProfile)).isEqualTo(200);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM spring_session WHERE principal_name = ?", Integer.class,
                admin.toString())).isOne();
        // A new login carries the marker and works.
        Cookie fresh = login("player@example.com", PASSWORD, "192.0.2.50").getCookie("SESSION");
        assertThat(mockMvc.perform(get("/api/v1/users/me").cookie(fresh)).andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void tokensPasswordsAndAddressesNeverAppearInTheLog(CapturedOutput output) throws Exception {
        accounts.unverified("secret-address@example.com", PASSWORD);
        flow.resend("secret-address@example.com", "192.0.2.51");
        String token = flow.deliverToken("secret-address@example.com");
        flow.confirm(token, "wrong-password-1234", "192.0.2.51");
        flow.confirm(token, PASSWORD, "192.0.2.51");

        assertThat(output.getAll()).doesNotContain(token, PASSWORD, "wrong-password-1234", "secret-address@example.com");
    }

    // ------------------------------------------------------------------ helpers

    private MockHttpServletResponse login(String email, String password, String clientIp) throws Exception {
        RealCsrfToken csrf = RealCsrfToken.fetch(mockMvc);
        return mockMvc.perform(post(LOGIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}").with(csrf)
                        .with(request -> {
                            request.setRemoteAddr(clientIp);
                            return request;
                        }))
                .andReturn().getResponse();
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private static String content(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static void expectProblem(MockHttpServletResponse response, ProblemCode code) throws Exception {
        String body = content(response);
        assertThat(response.getStatus()).as(body).isEqualTo(code.status().value());
        JsonNode json = Json31.mapper().readTree(body);
        assertThat(json.path("code").asText()).as(body).isEqualTo(code.name());
        assertThat(body).doesNotContain("Exception", "com.casino", "SQL");
    }
}
