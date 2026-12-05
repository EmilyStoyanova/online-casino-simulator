package com.casino.auth.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.casino.auth.exception.ProblemAuthenticationEntryPoint;
import com.casino.auth.service.SessionSignInService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

class VerifiedSessionFilterTest {

    @Test
    void aPlayerSessionWithoutTheMarkerIsEnded() throws Exception {
        MockHttpServletRequest request = requestWithSession("ROLE_PLAYER", false);
        MockHttpSession session = (MockHttpSession) request.getSession(false);

        new VerifiedSessionFilter().doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(session.isInvalid()).isTrue();
        assertThat(request.getAttribute(ProblemAuthenticationEntryPoint.SESSION_ENDED)).isEqualTo(Boolean.TRUE);
    }

    @Test
    void markedPlayerSessionsAdministratorSessionsAndAnonymousSessionsStay() throws Exception {
        for (MockHttpServletRequest request : List.of(requestWithSession("ROLE_PLAYER", true), requestWithSession("ROLE_ADMIN", false),
                anonymousSession())) {
            MockHttpSession session = (MockHttpSession) request.getSession(false);
            new VerifiedSessionFilter().doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
            assertThat(session.isInvalid()).isFalse();
        }
        // Without a session nothing is created.
        MockHttpServletRequest none = new MockHttpServletRequest();
        new VerifiedSessionFilter().doFilter(none, new MockHttpServletResponse(), new MockFilterChain());
        assertThat(none.getSession(false)).isNull();
    }

    private static MockHttpServletRequest requestWithSession(String role, boolean marked) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
                UsernamePasswordAuthenticationToken.authenticated("id", null, List.of(new SimpleGrantedAuthority(role)))));
        if (marked) {
            session.setAttribute(SessionSignInService.EMAIL_VERIFICATION_ENFORCED, Boolean.TRUE);
        }
        request.setSession(session);
        return request;
    }

    private static MockHttpServletRequest anonymousSession() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(new MockHttpSession());
        return request;
    }
}
