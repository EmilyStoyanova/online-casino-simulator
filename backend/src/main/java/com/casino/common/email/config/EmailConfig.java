package com.casino.common.email.config;

import java.net.http.HttpClient;
import java.time.Clock;
import java.util.Arrays;

import com.casino.common.email.service.BrevoEmailSender;
import com.casino.common.email.service.EmailSender;
import com.casino.common.email.service.FileEmailSender;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * The {@link EmailSender} of {@code app.email.provider}, checked at start-up:
 * <ul>
 *   <li>{@code brevo} needs {@code BREVO_API_KEY}, {@code BREVO_SENDER_EMAIL} and {@code BREVO_SENDER_NAME}
 *       and an {@code https} base URL; the error names the missing variable, never a value;</li>
 *   <li>{@code file} is refused on a public deployment (profile {@code render} or
 *       {@code app.security.https-only}), where emails must really be sent.</li>
 * </ul>
 * Automated tests register their own in-memory sender before the context starts (test classpath:
 * {@code TestEmailContextCustomizerFactory}); this bean then backs off.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EmailProperties.class)
class EmailConfig {

    @Bean
    @ConditionalOnMissingBean(EmailSender.class)
    EmailSender emailSender(EmailProperties properties, Environment environment, Clock clock) {
        return switch (properties.provider()) {
            case BREVO -> brevo(properties.brevo());
            case FILE -> file(properties.file(), environment, clock);
        };
    }

    private static EmailSender brevo(EmailProperties.Brevo brevo) {
        require(brevo.apiKey(), "BREVO_API_KEY");
        require(brevo.senderEmail(), "BREVO_SENDER_EMAIL");
        require(brevo.senderName(), "BREVO_SENDER_NAME");
        if (!"https".equalsIgnoreCase(brevo.baseUrl().getScheme())) {
            throw new IllegalStateException("app.email.brevo.base-url must be an https URL");
        }
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(brevo.connectTimeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(brevo.readTimeout());
        return new BrevoEmailSender(RestClient.builder().requestFactory(requestFactory), brevo.baseUrl(),
                brevo.apiKey().strip(), brevo.senderEmail().strip(), brevo.senderName().strip());
    }

    private static EmailSender file(EmailProperties.File file, Environment environment, Clock clock) {
        boolean publicDeployment = Arrays.asList(environment.getActiveProfiles()).contains("render")
                || environment.getProperty("app.security.https-only", Boolean.class, false);
        if (publicDeployment) {
            throw new IllegalStateException("APP_EMAIL_PROVIDER=file is for local development only; a public "
                    + "deployment must send emails (APP_EMAIL_PROVIDER=brevo)");
        }
        return new FileEmailSender(file.directory(), file.retention(), clock);
    }

    static void require(String value, String variable) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("APP_EMAIL_PROVIDER=brevo requires " + variable);
        }
        if (value.strip().matches("([\"']).*\\1")) {
            // `.env` is imported as a properties file, which keeps quotes as part of the value.
            throw new IllegalStateException(variable + " is enclosed in quotes; remove them");
        }
    }
}
