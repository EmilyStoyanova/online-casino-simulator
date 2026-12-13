package com.casino.auth.config;

import com.casino.auth.controller.LegalAcceptanceInterceptor;
import com.casino.auth.controller.RegistrationAttemptInterceptor;
import com.casino.auth.service.RegistrationService;
import com.casino.user.service.UserAccountService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Spring MVC settings of the {@code auth} module: registration throttling before body validation, and the
 * acceptance of the legal documents before the protected features.
 */
@Configuration(proxyBeanMethods = false)
public class AuthWebConfig implements WebMvcConfigurer {

    static final String REGISTER_PATH = "/api/v1/auth/register";

    /**
     * Open without an accepted Terms of Use version: the own profile (reading, correction, acceptance and
     * deletion), sign-in, sign-out and the email links, the interest catalogue and the system status.
     */
    static final String[] LEGAL_ACCEPTANCE_EXEMPT = {"/api/v1/users/me", "/api/v1/users/me/**", "/api/v1/auth/**",
            "/api/v1/interests", "/api/v1/interests/**", "/api/v1/system/**"};

    private final ObjectProvider<RegistrationService> registrationService;
    private final ObjectProvider<UserAccountService> userAccountService;

    public AuthWebConfig(ObjectProvider<RegistrationService> registrationService,
                         ObjectProvider<UserAccountService> userAccountService) {
        this.registrationService = registrationService;
        this.userAccountService = userAccountService;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new RegistrationAttemptInterceptor(registrationService)).addPathPatterns(REGISTER_PATH);
        registry.addInterceptor(new LegalAcceptanceInterceptor(userAccountService)).addPathPatterns("/api/**")
                .excludePathPatterns(LEGAL_ACCEPTANCE_EXEMPT);
    }
}
