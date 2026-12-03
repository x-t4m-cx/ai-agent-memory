package com.agentmemory.user_project_service.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityPropertiesTest {

    @Test
    void shouldProvideSecureSessionDefaults() {
        SecurityProperties properties = new SecurityProperties();

        assertThat(properties.getSessionIdleTimeout()).isEqualTo(Duration.ofMinutes(30));
        assertThat(properties.getSessionAbsoluteTimeout()).isEqualTo(Duration.ofHours(12));
        assertThat(properties.getSessionTouchInterval()).isEqualTo(Duration.ofMinutes(1));
        assertThat(properties.getTokenPrefixLength()).isEqualTo(12);
    }

    @Test
    void shouldProvideProductionGradeArgon2Defaults() {
        SecurityProperties.Argon2 argon2 = new SecurityProperties().getArgon2();

        assertThat(argon2.getSaltLength()).isGreaterThanOrEqualTo(16);
        assertThat(argon2.getHashLength()).isGreaterThanOrEqualTo(32);
        assertThat(argon2.getParallelism()).isGreaterThanOrEqualTo(1);
        assertThat(argon2.getMemoryKb()).isGreaterThanOrEqualTo(65536);
        assertThat(argon2.getIterations()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void shouldAllowOverridingProperties() {
        SecurityProperties properties = new SecurityProperties();
        properties.setSessionIdleTimeout(Duration.ofMinutes(5));
        properties.setSessionAbsoluteTimeout(Duration.ofHours(1));
        properties.setSessionTouchInterval(Duration.ofSeconds(30));
        properties.setTokenPrefixLength(8);
        properties.getArgon2().setMemoryKb(131072);
        properties.getArgon2().setIterations(4);

        assertThat(properties.getSessionIdleTimeout()).isEqualTo(Duration.ofMinutes(5));
        assertThat(properties.getSessionAbsoluteTimeout()).isEqualTo(Duration.ofHours(1));
        assertThat(properties.getSessionTouchInterval()).isEqualTo(Duration.ofSeconds(30));
        assertThat(properties.getTokenPrefixLength()).isEqualTo(8);
        assertThat(properties.getArgon2().getMemoryKb()).isEqualTo(131072);
        assertThat(properties.getArgon2().getIterations()).isEqualTo(4);
    }
}
