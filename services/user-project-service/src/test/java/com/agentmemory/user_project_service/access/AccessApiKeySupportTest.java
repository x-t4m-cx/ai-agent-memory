package com.agentmemory.user_project_service.access;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccessApiKeySupportTest {

    private final SecureRandom secureRandom = new SecureRandom();

    @Test
    void shouldGenerateUrlSafeKeyOfExpectedLength() {
        String rawKey = ApiKeySupport.generateRawKey(secureRandom);

        assertThat(rawKey).hasSize(43).matches("[A-Za-z0-9_-]+");
    }

    @Test
    void shouldGenerateDifferentKeys() {
        String first = ApiKeySupport.generateRawKey(secureRandom);
        String second = ApiKeySupport.generateRawKey(secureRandom);

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void shouldReturnFirstTwelveCharactersAsPrefix() {
        String rawKey = ApiKeySupport.generateRawKey(secureRandom);

        assertThat(ApiKeySupport.prefix(rawKey)).isEqualTo(rawKey.substring(0, 12));
    }

    @Test
    void shouldRejectShortKeyForPrefix() {
        assertThatThrownBy(() -> ApiKeySupport.prefix("short")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ApiKeySupport.prefix(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldComputeKnownSha256Hash() {
        assertThat(ApiKeySupport.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void shouldCompareHashes() {
        String hash = ApiKeySupport.sha256Hex("value");

        assertThat(ApiKeySupport.constantTimeEquals(hash, hash)).isTrue();
        assertThat(ApiKeySupport.constantTimeEquals(hash, ApiKeySupport.sha256Hex("other"))).isFalse();
        assertThat(ApiKeySupport.constantTimeEquals(null, hash)).isFalse();
        assertThat(ApiKeySupport.constantTimeEquals(hash, null)).isFalse();
    }
}
