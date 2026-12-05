package com.casino;

import java.util.List;
import java.util.Map;

import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;

/**
 * Registered in {@code META-INF/spring.factories} of the test classpath, so it applies to every Spring
 * test context, including web slices. Two independent safeguards keep tests away from real email:
 * <ol>
 *   <li>a {@link RecordingEmailSender} bean is registered before the context starts, so the production
 *       {@code EmailSender} bean backs off ({@code @ConditionalOnMissingBean});</li>
 *   <li>the email settings are overridden with the highest precedence (above a developer's {@code .env}
 *       and OS environment): file provider, no Brevo key, an unreachable Brevo URL.</li>
 * </ol>
 * It also supplies a default {@code APP_PUBLIC_BASE_URL} with the lowest precedence, for profiles that
 * require one (e.g. {@code render}).
 */
public class TestEmailContextCustomizerFactory implements ContextCustomizerFactory {

    @Override
    public ContextCustomizer createContextCustomizer(Class<?> testClass, List<ContextConfigurationAttributes> attributes) {
        return new Customizer();
    }

    static final class Customizer implements ContextCustomizer {

        @Override
        public void customizeContext(ConfigurableApplicationContext context, MergedContextConfiguration config) {
            var sources = context.getEnvironment().getPropertySources();
            sources.addFirst(new MapPropertySource("testEmailIsolation", Map.of(
                    "app.email.provider", "file",
                    "app.email.brevo.api-key", "",
                    "app.email.brevo.base-url", "https://127.0.0.1:9",
                    "app.email.file.directory", System.getProperty("java.io.tmpdir") + "/casino-test-mail")));
            sources.addLast(new MapPropertySource("testPublicBaseUrl", Map.of("APP_PUBLIC_BASE_URL", "https://casino.test")));
            context.getBeanFactory().registerSingleton("recordingEmailSender", new RecordingEmailSender());
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Customizer;
        }

        @Override
        public int hashCode() {
            return Customizer.class.hashCode();
        }
    }
}
