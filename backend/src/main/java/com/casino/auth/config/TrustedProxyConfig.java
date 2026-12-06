package com.casino.auth.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Registers {@link TrustedProxyClientAddressFilter} before every other filter, so that Spring Security,
 * the controllers and throttling all see the resolved client address.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TrustedProxyProperties.class)
public class TrustedProxyConfig {

    private static final Logger log = LoggerFactory.getLogger(TrustedProxyConfig.class);

    @Bean
    FilterRegistrationBean<TrustedProxyClientAddressFilter> trustedProxyClientAddressFilter(TrustedProxyProperties properties) {
        TrustedProxyClientAddressFilter filter = new TrustedProxyClientAddressFilter(properties.secrets());
        if (filter.enabled()) {
            log.info("Requests with a valid X-Origin-Secret (the Vercel rewrite) use the left-most X-Forwarded-For "
                    + "entry as the client address; all other requests use the TCP peer");
        }
        FilterRegistrationBean<TrustedProxyClientAddressFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
