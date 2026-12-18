package com.casino.auth.controller;

import java.util.UUID;

import com.casino.auth.exception.LegalAcceptanceRequiredException;
import com.casino.user.service.UserAccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
 * <p>Checked on every protected request with one primary-key read of the account. Nothing is cached in the
 * session: concurrent first requests of a new session would otherwise write the same session attribute at
 * once, which Spring Session JDBC rejects (duplicate key). New versions ({@code app.legal.*}) apply at once.
 * Exceptions thrown here are rendered by {@code GlobalExceptionHandler}.
 */
public class LegalAcceptanceInterceptor implements HandlerInterceptor {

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
        if (service != null && service.legalAcceptanceRequired(UUID.fromString(authentication.getName()))) {
            throw new LegalAcceptanceRequiredException();
        }
        return true;
    }
}
