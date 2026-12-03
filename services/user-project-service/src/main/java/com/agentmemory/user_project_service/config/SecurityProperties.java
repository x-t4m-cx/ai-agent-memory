package com.agentmemory.user_project_service.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Параметры безопасности: время жизни сессий и политика хэширования паролей.
 */
@Validated
@ConfigurationProperties(prefix = "app.security")
public class SecurityProperties {

    /** Период неактивности, после которого сессия завершается. */
    @NotNull
    private Duration sessionIdleTimeout = Duration.ofMinutes(30);

    /** Абсолютный срок жизни сессии независимо от активности. */
    @NotNull
    private Duration sessionAbsoluteTimeout = Duration.ofHours(12);

    /** Минимальный интервал между обновлениями времени последней активности. */
    @NotNull
    private Duration sessionTouchInterval = Duration.ofMinutes(1);

    /** Длина префикса токена, сохраняемого в открытом виде для идентификации. */
    @Min(4)
    private int tokenPrefixLength = 12;

    /** Параметры Argon2id. */
    @NotNull
    private final Argon2 argon2 = new Argon2();

    public Duration getSessionIdleTimeout() {
        return sessionIdleTimeout;
    }

    public void setSessionIdleTimeout(Duration sessionIdleTimeout) {
        this.sessionIdleTimeout = sessionIdleTimeout;
    }

    public Duration getSessionAbsoluteTimeout() {
        return sessionAbsoluteTimeout;
    }

    public void setSessionAbsoluteTimeout(Duration sessionAbsoluteTimeout) {
        this.sessionAbsoluteTimeout = sessionAbsoluteTimeout;
    }

    public Duration getSessionTouchInterval() {
        return sessionTouchInterval;
    }

    public void setSessionTouchInterval(Duration sessionTouchInterval) {
        this.sessionTouchInterval = sessionTouchInterval;
    }

    public int getTokenPrefixLength() {
        return tokenPrefixLength;
    }

    public void setTokenPrefixLength(int tokenPrefixLength) {
        this.tokenPrefixLength = tokenPrefixLength;
    }

    public Argon2 getArgon2() {
        return argon2;
    }

    /**
     * Параметры Argon2id, обеспечивающие стойкость к полному перебору.
     */
    public static class Argon2 {

        @Min(8)
        private int saltLength = 16;

        @Min(16)
        private int hashLength = 32;

        @Min(1)
        private int parallelism = 4;

        /** Объём памяти в килобайтах: 65536 КиБ = 64 МиБ. */
        @Min(8192)
        private int memoryKb = 65536;

        @Min(2)
        private int iterations = 3;

        public int getSaltLength() {
            return saltLength;
        }

        public void setSaltLength(int saltLength) {
            this.saltLength = saltLength;
        }

        public int getHashLength() {
            return hashLength;
        }

        public void setHashLength(int hashLength) {
            this.hashLength = hashLength;
        }

        public int getParallelism() {
            return parallelism;
        }

        public void setParallelism(int parallelism) {
            this.parallelism = parallelism;
        }

        public int getMemoryKb() {
            return memoryKb;
        }

        public void setMemoryKb(int memoryKb) {
            this.memoryKb = memoryKb;
        }

        public int getIterations() {
            return iterations;
        }

        public void setIterations(int iterations) {
            this.iterations = iterations;
        }
    }
}
