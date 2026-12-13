package com.casino.auth.controller;

import java.util.UUID;

import com.casino.auth.exception.LegalAcceptanceRequiredException;
import com.casino.user.service.UserAccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Keeps players who have not accepted the current Terms of Use or acknowledged the current Privacy Policy
 * away from the protected features (V13): {@code 403 LEGAL_ACCEPTANCE_REQUIRED}. Registered for
 * {@code /api/**} except the paths that must stay open ({@code AuthWebConfig}): the own profile (also its
 * correction and the account deletion), the acceptance, sign-in and sign-out, the interest catalogue and
 * the system status. Administrators are exempt.
 *
 * <p>Checked once per session and version pair: when the account has accepted the current versions, the
 * session remembers them ({@link #ACCEPTED_VERSIONS}) and later requests need no query. New versions
 * ({@code app.legal.*}) no longer match, so the next request checks the account again. Exceptions thrown
 * here are rendered by {@code GlobalExceptionHandler}.
 */
public class LegalAcceptanceInterceptor implements HandlerInterceptor {

    /** Session attribute: the current document versions this session's account has accepted. */
    static final String ACCEPTED_VERSIONS = LegalAcceptanceInterceptor.class.getName() + ".ACCEPTED_VERSIONS";

    private static final String PLAYER_AUTHORITY = "ROLE_PLAYER";

    private final ObjectProvider<UserAccountService> accounts;

    /** Resolved per request, so Spring MVC test slices without the service still start. */
    public LegalAcceptanceInterceptor(ObjectProvider<UserAccountService> accounts) {
        this.accounts = accounts;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authentication.getAuthorities().stream()
                .noneMatch(authority -> PLAYER_AUTHORITY.equals(authority.getAuthority()))) {
            return true;
        }
        UserAccountService service = accounts.getIfAvailable();
        if (service == null) {
            return true;
        }
        String current = service.currentLegalVersions();
        HttpSession session = request.getSession(false);
        if (session != null && current.equals(session.getAttribute(ACCEPTED_VERSIONS))) {
            return true;
        }
        if (service.legalAcceptanceRequired(UUID.fromString(authentication.getName()))) {
            throw new LegalAcceptanceRequiredException();
        }
        if (session != null) {
            session.setAttribute(ACCEPTED_VERSIONS, current);
        }
        return true;
    }
}
