package com.casino.auth.config;

import java.io.IOException;

import com.casino.auth.exception.ProblemAuthenticationEntryPoint;
import com.casino.auth.service.SessionSignInService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Ends signed-in <b>player</b> sessions that were created before email verification was enforced: they
 * lack {@link SessionSignInService#EMAIL_VERIFICATION_ENFORCED}, which every login sets now. Such a
 * session is invalidated on its next request, which then continues as anonymous ({@code 401
 * SESSION_EXPIRED} on protected operations); the player signs in again, which requires a verified
 * address. This also covers sessions that an older instance creates during a rolling deployment.
 *
 * <p>Administrator sessions are never touched (administrators are exempt from verification). Like
 * {@link AbsoluteSessionTimeoutFilter}, it reads only the session that is loaded anyway: no query, no
 * new session.
 */
public class VerifiedSessionFilter extends OncePerRequestFilter {

    static final String PLAYER_AUTHORITY = "ROLE_PLAYER";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session != null && legacyPlayerSession(session)) {
            session.invalidate();
            request.setAttribute(ProblemAuthenticationEntryPoint.SESSION_ENDED, Boolean.TRUE);
        }
        chain.doFilter(request, response);
    }

    private static boolean legacyPlayerSession(HttpSession session) {
        if (Boolean.TRUE.equals(session.getAttribute(SessionSignInService.EMAIL_VERIFICATION_ENFORCED))) {
            return false;
        }
        Object context = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        if (!(context instanceof SecurityContext securityContext)) {
            return false;
        }
        Authentication authentication = securityContext.getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> PLAYER_AUTHORITY.equals(authority.getAuthority()));
    }
}
