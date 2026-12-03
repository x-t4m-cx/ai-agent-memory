package com.agentmemory.user_project_service.auth;

import com.agentmemory.user_project_service.config.SecurityProperties;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.UserSession;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.UserSessionRepository;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");
    private static final String RAW_TOKEN = "active-session-token-1234567890";
    private static final Duration IDLE_TIMEOUT = Duration.ofMinutes(30);
    private static final Duration ABSOLUTE_TIMEOUT = Duration.ofHours(12);
    private static final Duration TOUCH_INTERVAL = Duration.ofMinutes(1);

    @Mock
    private UserSessionRepository userSessionRepository;

    private SecurityProperties securityProperties;

    private SessionService sessionService;

    @BeforeEach
    void setUp() {
        securityProperties = new SecurityProperties();
        securityProperties.setSessionIdleTimeout(IDLE_TIMEOUT);
        securityProperties.setSessionAbsoluteTimeout(ABSOLUTE_TIMEOUT);
        securityProperties.setSessionTouchInterval(TOUCH_INTERVAL);
        securityProperties.setTokenPrefixLength(12);
        sessionService = new SessionService(userSessionRepository, securityProperties,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void createStoresOnlyHashAndPrefixWithAbsoluteExpiry() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);

        SessionCreated created = sessionService.create(user);

        assertThat(created.rawToken()).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(created.expiresAt()).isEqualTo(NOW.plus(ABSOLUTE_TIMEOUT));

        ArgumentCaptor<UserSession> captor = ArgumentCaptor.forClass(UserSession.class);
        verify(userSessionRepository).save(captor.capture());
        UserSession saved = captor.getValue();
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getTokenHash()).isEqualTo(sha256Hex(created.rawToken()));
        assertThat(saved.getTokenHash()).hasSize(64);
        assertThat(saved.getTokenHash()).isNotEqualTo(created.rawToken());
        assertThat(saved.getTokenPrefix()).isEqualTo(created.rawToken().substring(0, 12));
        assertThat(saved.getLastUsedAt()).isEqualTo(NOW);
        assertThat(saved.getExpiresAt()).isEqualTo(NOW.plus(ABSOLUTE_TIMEOUT));
        assertThat(saved.getRevokedAt()).isNull();
    }

    @Test
    void createGeneratesDifferentTokensForEverySession() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);

        SessionCreated first = sessionService.create(user);
        SessionCreated second = sessionService.create(user);

        assertThat(first.rawToken()).isNotEqualTo(second.rawToken());
        verify(userSessionRepository, times(2)).save(any(UserSession.class));
    }

    @Test
    void authenticateReturnsUserForActiveSession() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        UserSession session = activeSession(user, RAW_TOKEN, NOW);
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.of(session));

        Optional<AuthenticatedUser> result = sessionService.authenticate(RAW_TOKEN);

        assertThat(result).isPresent();
        AuthenticatedUser authenticatedUser = result.orElseThrow();
        assertThat(authenticatedUser.getId()).isEqualTo(user.getId());
        assertThat(authenticatedUser.getLogin()).isEqualTo("john.doe");
        assertThat(authenticatedUser.getRoles()).containsExactly(RoleName.DEVELOPER);
        verify(userSessionRepository, never()).save(any(UserSession.class));
    }

    @Test
    void authenticateReturnsEmptyForUnknownToken() {
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.empty());

        assertThat(sessionService.authenticate(RAW_TOKEN)).isEmpty();
    }

    @Test
    void authenticateReturnsEmptyForBlankTokenWithoutRepositoryCall() {
        assertThat(sessionService.authenticate(null)).isEmpty();
        assertThat(sessionService.authenticate("")).isEmpty();
        assertThat(sessionService.authenticate("   ")).isEmpty();

        verifyNoInteractions(userSessionRepository);
    }

    @Test
    void authenticateReturnsEmptyWhenIdleTimeoutExpired() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        UserSession session = session(user, RAW_TOKEN, NOW.minus(IDLE_TIMEOUT).minusSeconds(1),
                NOW.plus(ABSOLUTE_TIMEOUT));
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.of(session));

        assertThat(sessionService.authenticate(RAW_TOKEN)).isEmpty();
        verify(userSessionRepository, never()).save(any(UserSession.class));
    }

    @Test
    void authenticateReturnsEmptyWhenAbsoluteTimeoutExpired() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        UserSession session = session(user, RAW_TOKEN, NOW, NOW.minusSeconds(1));
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.of(session));

        assertThat(sessionService.authenticate(RAW_TOKEN)).isEmpty();
    }

    @Test
    void authenticateReturnsEmptyForRevokedSession() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        UserSession session = activeSession(user, RAW_TOKEN, NOW);
        session.revoke(NOW.minus(Duration.ofMinutes(5)));
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.of(session));

        assertThat(sessionService.authenticate(RAW_TOKEN)).isEmpty();
    }

    @Test
    void authenticateReturnsEmptyForDisabledUser() {
        User user = AuthFixtures
                .disabled(AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER));
        UserSession session = activeSession(user, RAW_TOKEN, NOW);
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.of(session));

        assertThat(sessionService.authenticate(RAW_TOKEN)).isEmpty();
    }

    @Test
    void authenticateTouchesLastUsedAtAfterTouchInterval() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        UserSession session = activeSession(user, RAW_TOKEN, NOW.minus(TOUCH_INTERVAL).minusSeconds(1));
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.of(session));

        assertThat(sessionService.authenticate(RAW_TOKEN)).isPresent();
        assertThat(session.getLastUsedAt()).isEqualTo(NOW);
        verify(userSessionRepository).save(session);
    }

    @Test
    void authenticateDoesNotTouchWithinTouchInterval() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        Instant lastUsedAt = NOW.minusSeconds(10);
        UserSession session = activeSession(user, RAW_TOKEN, lastUsedAt);
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.of(session));

        assertThat(sessionService.authenticate(RAW_TOKEN)).isPresent();
        assertThat(session.getLastUsedAt()).isEqualTo(lastUsedAt);
        verify(userSessionRepository, never()).save(any(UserSession.class));
    }

    @Test
    void revokeMarksSessionAsRevoked() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        UserSession session = activeSession(user, RAW_TOKEN, NOW);
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.of(session));

        sessionService.revoke(RAW_TOKEN);

        assertThat(session.getRevokedAt()).isEqualTo(NOW);
        verify(userSessionRepository).save(session);
    }

    @Test
    void revokeIsIdempotent() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        Instant revokedAt = NOW.minus(Duration.ofMinutes(10));
        UserSession session = activeSession(user, RAW_TOKEN, NOW);
        session.revoke(revokedAt);
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.of(session));

        sessionService.revoke(RAW_TOKEN);

        assertThat(session.getRevokedAt()).isEqualTo(revokedAt);
        verify(userSessionRepository, never()).save(any(UserSession.class));
    }

    @Test
    void revokeIgnoresUnknownToken() {
        when(userSessionRepository.findByTokenHash(sha256Hex(RAW_TOKEN))).thenReturn(Optional.empty());

        sessionService.revoke(RAW_TOKEN);

        verify(userSessionRepository, never()).save(any(UserSession.class));
    }

    @Test
    void revokeIgnoresBlankTokenWithoutRepositoryCall() {
        sessionService.revoke(null);
        sessionService.revoke("");

        verifyNoInteractions(userSessionRepository);
    }

    @Test
    void cleanupDeletesExpiredRevokedAndIdleSessions() {
        Instant idleThreshold = NOW.minus(IDLE_TIMEOUT);
        when(userSessionRepository.deleteExpiredOrIdle(NOW, idleThreshold)).thenReturn(3);

        sessionService.cleanupExpiredSessions();

        verify(userSessionRepository).deleteExpiredOrIdle(NOW, idleThreshold);
    }

    @Test
    void cleanupWithoutExpiredSessionsCompletes() {
        Instant idleThreshold = NOW.minus(IDLE_TIMEOUT);
        when(userSessionRepository.deleteExpiredOrIdle(NOW, idleThreshold)).thenReturn(0);

        sessionService.cleanupExpiredSessions();

        verify(userSessionRepository).deleteExpiredOrIdle(NOW, idleThreshold);
    }

    private static UserSession activeSession(User user, String rawToken, Instant lastUsedAt) {
        return session(user, rawToken, lastUsedAt, NOW.plus(ABSOLUTE_TIMEOUT));
    }

    private static UserSession session(User user, String rawToken, Instant lastUsedAt, Instant expiresAt) {
        return new UserSession(user, sha256Hex(rawToken), rawToken.substring(0, 12), lastUsedAt, expiresAt);
    }

    private static String sha256Hex(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte element : hash) {
                builder.append(String.format("%02x", element));
            }
            return builder.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Алгоритм SHA-256 недоступен", exception);
        }
    }
}
