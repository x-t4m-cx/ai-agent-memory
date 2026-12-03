package com.agentmemory.user_project_service.auth;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SessionTokensTest {

    @Test
    void generateReturnsBase64UrlTokenOf32Bytes() {
        String token = SessionTokens.generate(new SecureRandom());

        assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
    }

    @Test
    void generateProducesUniqueTokens() {
        SecureRandom random = new SecureRandom();
        Set<String> tokens = new HashSet<>();
        for (int index = 0; index < 100; index++) {
            tokens.add(SessionTokens.generate(random));
        }

        assertThat(tokens).hasSize(100);
    }

    @Test
    void hashReturnsKnownSha256Hex() {
        assertThat(SessionTokens.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void hashIsDeterministicAnd64CharactersLong() {
        String first = SessionTokens.hash("session-token");
        String second = SessionTokens.hash("session-token");

        assertThat(first).isEqualTo(second).hasSize(64).matches("[0-9a-f]{64}");
    }

    @Test
    void prefixReturnsFirstCharacters() {
        assertThat(SessionTokens.prefix("0123456789abcdef", 12)).isEqualTo("0123456789ab");
    }

    @Test
    void prefixIsLimitedByTokenLength() {
        assertThat(SessionTokens.prefix("short", 12)).isEqualTo("short");
        assertThat(SessionTokens.prefix("short", -1)).isEmpty();
    }
}
