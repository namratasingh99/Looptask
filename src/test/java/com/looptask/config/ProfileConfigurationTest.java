package com.looptask.config;

import com.looptask.security.InMemoryRateLimiter;
import com.looptask.security.RestAccessDeniedHandler;
import com.looptask.security.RestAuthenticationEntryPoint;
import com.looptask.common.HealthController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.ForwardedHeaderFilter;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies Railway production fail-fast placeholders, dynamic PORT fallback,
 * forwarded proxy header handling, and local dev profile compatibility.
 */
class ProfileConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(PlaceholderConfig.class);

    @Configuration
    static class PlaceholderConfig {
        @org.springframework.context.annotation.Bean
        static PropertySourcesPlaceholderConfigurer propertySourcesPlaceholderConfigurer() {
            return new PropertySourcesPlaceholderConfigurer();
        }
    }

    @Configuration
    static class RequiredProdBindings {
        @Value("${spring.datasource.url}")
        private String dbUrl;
        @Value("${spring.datasource.username}")
        private String dbUser;
        @Value("${spring.datasource.password}")
        private String dbPassword;
        @Value("${looptask.app.base-url}")
        private String baseUrl;
        @Value("${looptask.cors.allowed-origins}")
        private String allowedOrigins;
    }

    @Test
    void devProfileRetainsLocalDefaultsAndSupportsDynamicPort() {
        runner.withPropertyValues("PORT=18085")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    Environment env = ctx.getEnvironment();
                    assertThat(env.acceptsProfiles(Profiles.of("dev"))).isTrue();
                    assertThat(env.getProperty("server.port")).isEqualTo("18085");
                    assertThat(env.getProperty("server.servlet.session.cookie.secure")).isEqualTo("false");
                    assertThat(env.getProperty("looptask.cors.allowed-origins")).isEqualTo("http://localhost:8080");
                    assertThat(env.getProperty("looptask.app.base-url")).isEqualTo("http://localhost:8080");
                });
    }

    @Test
    void prodProfileFailsFastWhenEachRequiredVariableIsMissing() {
        List<String> requiredKeys = List.of(
                "LOOPTASK_DB_URL",
                "LOOPTASK_DB_USER",
                "LOOPTASK_DB_PASSWORD",
                "LOOPTASK_BASE_URL",
                "LOOPTASK_ALLOWED_ORIGINS"
        );

        for (String missingKey : requiredKeys) {
            List<String> presentPairs = requiredKeys.stream()
                    .filter(k -> !k.equals(missingKey))
                    .map(k -> switch (k) {
                        case "LOOPTASK_DB_URL" -> "LOOPTASK_DB_URL=jdbc:mysql://mysql.railway.internal:3306/railway";
                        case "LOOPTASK_DB_USER" -> "LOOPTASK_DB_USER=railway";
                        case "LOOPTASK_DB_PASSWORD" -> "LOOPTASK_DB_PASSWORD=strong-secret";
                        case "LOOPTASK_BASE_URL" -> "LOOPTASK_BASE_URL=https://looptask.up.railway.app";
                        case "LOOPTASK_ALLOWED_ORIGINS" -> "LOOPTASK_ALLOWED_ORIGINS=https://looptask.up.railway.app";
                        default -> "";
                    })
                    .toList();

            new ApplicationContextRunner()
                    .withInitializer(new ConfigDataApplicationContextInitializer())
                    .withUserConfiguration(PlaceholderConfig.class, RequiredProdBindings.class)
                    .withPropertyValues("spring.profiles.active=prod")
                    .withPropertyValues(presentPairs.toArray(String[]::new))
                    .run(ctx -> assertThat(ctx)
                            .as("prod profile must fail fast when %s is missing", missingKey)
                            .hasFailed());
        }
    }

    @Test
    void prodProfileAcceptsValidConfigurationAndConfiguresRailwayProxyAndPort() {
        runner.withUserConfiguration(RequiredProdBindings.class)
                .withPropertyValues(
                        "spring.profiles.active=prod",
                        "PORT=9090",
                        "LOOPTASK_DB_URL=jdbc:mysql://mysql.railway.internal:3306/railway",
                        "LOOPTASK_DB_USER=railway",
                        "LOOPTASK_DB_PASSWORD=strong-secret",
                        "LOOPTASK_BASE_URL=https://looptask.up.railway.app",
                        "LOOPTASK_ALLOWED_ORIGINS=https://looptask.up.railway.app"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    Environment env = ctx.getEnvironment();
                    assertThat(env.getProperty("server.port")).isEqualTo("9090");
                    assertThat(env.getProperty("server.forward-headers-strategy")).isEqualTo("framework");
                    assertThat(env.getProperty("server.servlet.session.cookie.secure")).isEqualTo("true");
                    assertThat(env.getProperty("spring.jpa.show-sql")).isEqualTo("false");
                    assertThat(env.resolvePlaceholders("${spring.datasource.url}"))
                            .isEqualTo("jdbc:mysql://mysql.railway.internal:3306/railway");
                    assertThat(env.resolvePlaceholders("${looptask.cors.allowed-origins}"))
                            .isEqualTo("https://looptask.up.railway.app");
                    assertThat(env.resolvePlaceholders("${looptask.app.base-url}"))
                            .isEqualTo("https://looptask.up.railway.app");
                });
    }

    @Test
    void forwardedHeaderFilterExtractsHttpsSchemeAndClientIpBehindRailwayProxy() throws Exception {
        ForwardedHeaderFilter filter = new ForwardedHeaderFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/health");
        request.setRemoteAddr("100.64.0.10");
        request.addHeader("X-Forwarded-Proto", "https");
        request.addHeader("X-Forwarded-Host", "looptask.up.railway.app");
        request.addHeader("X-Forwarded-Port", "443");
        request.addHeader("X-Forwarded-For", "203.0.113.42, 100.64.0.10");

        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        jakarta.servlet.ServletRequest wrapped = chain.getRequest();
        assertThat(wrapped.getScheme()).isEqualTo("https");
        assertThat(wrapped.isSecure()).isTrue();
        assertThat(wrapped.getRemoteAddr()).isEqualTo("203.0.113.42");
        assertThat(wrapped.getServerName()).isEqualTo("looptask.up.railway.app");
    }
}
