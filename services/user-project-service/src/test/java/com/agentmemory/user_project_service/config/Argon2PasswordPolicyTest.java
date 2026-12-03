package com.agentmemory.user_project_service.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class Argon2PasswordPolicyTest {

    private static final String RAW_PASSWORD = "Str0ng!Password#2026";

    @Test
    void shouldStorePasswordAsArgon2idHashAndVerifyIt() {
        SecurityProperties.Argon2 argon2 = new SecurityProperties().getArgon2();
        PasswordEncoder encoder = new Argon2PasswordEncoder(argon2.getSaltLength(), argon2.getHashLength(),
                argon2.getParallelism(), argon2.getMemoryKb(), argon2.getIterations());

        String hash = encoder.encode(RAW_PASSWORD);

        assertThat(hash).startsWith("$argon2id$");
        assertThat(hash).doesNotContain(RAW_PASSWORD);
        assertThat(encoder.matches(RAW_PASSWORD, hash)).isTrue();
        assertThat(encoder.matches("WrongPassword#2026", hash)).isFalse();
    }

    @Test
    void shouldUseRandomSaltForEveryHash() {
        SecurityProperties.Argon2 argon2 = new SecurityProperties().getArgon2();
        PasswordEncoder encoder = new Argon2PasswordEncoder(argon2.getSaltLength(), argon2.getHashLength(),
                argon2.getParallelism(), argon2.getMemoryKb(), argon2.getIterations());

        String first = encoder.encode(RAW_PASSWORD);
        String second = encoder.encode(RAW_PASSWORD);

        assertThat(first).isNotEqualTo(second);
        assertThat(encoder.matches(RAW_PASSWORD, first)).isTrue();
        assertThat(encoder.matches(RAW_PASSWORD, second)).isTrue();
    }
}
