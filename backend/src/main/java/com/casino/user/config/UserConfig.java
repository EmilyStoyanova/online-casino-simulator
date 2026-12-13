package com.casino.user.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Configuration of the {@code user} module. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LegalProperties.class)
public class UserConfig {
}
