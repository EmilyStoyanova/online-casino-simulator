package com.casino.user.controller;

import static com.casino.SessionCookies.cookie;
import static com.casino.SessionCookies.sessionCookie;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.casino.RealCsrfToken;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.core.util.Json31;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code GET/PUT /api/v1/users/me/preferences} (W6-4 V14, W6-5 V15) end to end: the defaults without a row, the stored
 * value afterwards, one row per user, only the session's own preferences, administrators too.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class UserPreferencesIT {

    private static final String PREFERENCES = "/api/v1/users/me/preferences";
    private static final String PASSWORD = "correct-horse-battery-9e4c";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TestDatabase testDatabase;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private TestAccounts accounts;
    private RealCsrfToken csrf;

    @BeforeEach
    void setUp() throws Exception {
        accounts = new TestAccounts(jdbcTemplate, passwordEncoder);
        csrf = RealCsrfToken.fetch(mockMvc);
    }

    @AfterEach
    void deleteRows() {
        testDatabase.reset();
    }

    @Test
    void theDefaultsUntilAChangeThenTheStoredValueForTheSessionUserOnly() throws Exception {
        UUID alice = accounts.active("alice@example.com", PASSWORD);
        UUID bob = accounts.active("bob@example.com", PASSWORD);
        Cookie aliceSession = signIn("alice@example.com");
        Cookie bobSession = signIn("bob@example.com");

        assertThat(preferences(aliceSession)).isEqualTo("SYSTEM,false");
        assertThat(rows(alice)).isZero();

        assertThat(json(update(aliceSession, "{\"reducedMotion\":\"ON\",\"soundEnabled\":true}", 200)).path("soundEnabled").asBoolean()).isTrue();
        assertThat(preferences(aliceSession)).isEqualTo("ON,true");
        assertThat(json(update(aliceSession, "{\"reducedMotion\":\"OFF\",\"soundEnabled\":false,\"userId\":\"" + bob + "\"}", 200))
                .path("reducedMotion").asText()).isEqualTo("OFF");
        assertThat(preferences(aliceSession)).isEqualTo("OFF,false");
        assertThat(rows(alice)).isEqualTo(1);
        // Another user's preferences are untouched, whatever the request says.
        assertThat(preferences(bobSession)).isEqualTo("SYSTEM,false");
        assertThat(rows(bob)).isZero();
    }

    @Test
    void invalidValuesTheCsrfTokenAndTheSessionAreChecked() throws Exception {
        accounts.active("carol@example.com", PASSWORD);
        Cookie session = signIn("carol@example.com");

        update(session, "{\"reducedMotion\":\"FAST\",\"soundEnabled\":true}", 400);
        update(session, "{\"reducedMotion\":\"ON\"}", 400);
        update(session, "{\"soundEnabled\":true}", 400);
        update(session, "{}", 400);
        assertThat(mockMvc.perform(put(PREFERENCES).cookie(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reducedMotion\":\"ON\",\"soundEnabled\":true}")).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mockMvc.perform(get(PREFERENCES)).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(preferences(session)).isEqualTo("SYSTEM,false");
    }

    @Test
    void administratorsAndPlayersBeforeTheLegalAcceptanceCanUseThem() throws Exception {
        accounts.activeAdministrator("admin@example.com", PASSWORD);
        UUID dave = accounts.active("dave@example.com", PASSWORD);
        accounts.withoutLegalAcceptance(dave);

        update(signIn("admin@example.com"), "{\"reducedMotion\":\"ON\",\"soundEnabled\":false}", 200);
        Cookie pending = signIn("dave@example.com");
        update(pending, "{\"reducedMotion\":\"ON\",\"soundEnabled\":true}", 200);
        assertThat(preferences(pending)).isEqualTo("ON,true");
    }

    private MockHttpServletResponse update(Cookie session, String body, int status) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(put(PREFERENCES).cookie(session).with(csrf)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
        assertThat(response.getStatus()).as(content(response)).isEqualTo(status);
        return response;
    }

    /** "reducedMotion,soundEnabled" as the server returns them. */
    private String preferences(Cookie session) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get(PREFERENCES).cookie(session)).andReturn().getResponse();
        assertThat(response.getStatus()).as(content(response)).isEqualTo(200);
        JsonNode body = json(response);
        return body.path("reducedMotion").asText() + "," + body.path("soundEnabled").asBoolean();
    }

    private int rows(UUID user) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM user_preferences WHERE user_id = ?", Integer.class, user);
    }

    private Cookie signIn(String email) throws Exception {
        MockHttpServletResponse login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}").with(csrf)
                .with(request -> {
                    request.setRemoteAddr("192.0.2.120");
                    return request;
                })).andReturn().getResponse();
        assertThat(login.getStatus()).as(content(login)).isEqualTo(200);
        return cookie(sessionCookie(login));
    }

    private static String content(MockHttpServletResponse response) throws Exception {
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static JsonNode json(MockHttpServletResponse response) throws Exception {
        return Json31.mapper().readTree(content(response));
    }
}
