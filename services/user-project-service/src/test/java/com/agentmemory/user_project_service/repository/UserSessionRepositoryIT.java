package com.agentmemory.user_project_service.repository;

import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.UserSession;
import com.agentmemory.user_project_service.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Интеграционные тесты {@link UserSessionRepository} на реальном PostgreSQL.
 */
@Transactional
class UserSessionRepositoryIT extends AbstractPostgresIntegrationTest {

    private static final String TOKEN_PREFIX = "session-tok";

    private static final Duration IDLE_TIMEOUT = Duration.ofMinutes(30);

    @Test
    void findsSessionByTokenHash() {
        User user = createUser("session-user");
        UserSession session = saveSession(user, "hash-found", Instant.now(), Instant.now().plusSeconds(3600));

        entityManager.flush();
        entityManager.clear();

        UserSession found = userSessionRepository.findByTokenHash("hash-found").orElseThrow();

        assertThat(found.getId()).isEqualTo(session.getId());
        assertThat(userSessionRepository.findByTokenHash("hash-unknown")).isEmpty();
    }

    @Test
    void findsAllSessionsOfUser() {
        User firstUser = createUser("first-session-user");
        User secondUser = createUser("second-session-user");
        Instant now = Instant.now();

        saveSession(firstUser, "hash-one", now, now.plusSeconds(3600));
        saveSession(firstUser, "hash-two", now, now.plusSeconds(3600));
        saveSession(secondUser, "hash-three", now, now.plusSeconds(3600));

        List<UserSession> sessions = userSessionRepository.findAllByUser_Id(firstUser.getId());

        assertThat(sessions).extracting(UserSession::getTokenHash).containsExactlyInAnyOrder("hash-one", "hash-two");
    }

    @Test
    void deletesExpiredRevokedAndIdleSessions() {
        User user = createUser("cleanup-user");
        Instant now = Instant.now();

        saveSession(user, "hash-active", now.minus(Duration.ofMinutes(1)), now.plus(Duration.ofHours(1)));
        saveSession(user, "hash-expired", now.minus(Duration.ofMinutes(1)), now.minus(Duration.ofSeconds(1)));
        UserSession revoked = saveSession(user, "hash-revoked", now.minus(Duration.ofMinutes(1)),
                now.plus(Duration.ofHours(1)));
        revoked.revoke(now.minus(Duration.ofMinutes(5)));
        saveSession(user, "hash-idle", now.minus(Duration.ofHours(2)), now.plus(Duration.ofHours(1)));

        entityManager.flush();

        int deleted = userSessionRepository.deleteExpiredOrIdle(now, now.minus(IDLE_TIMEOUT));

        entityManager.clear();

        assertThat(deleted).isEqualTo(3);
        assertThat(userSessionRepository.findAllByUser_Id(user.getId())).extracting(UserSession::getTokenHash)
                .containsExactly("hash-active");
    }

    @Test
    void keepsSessionsRegardlessOfExpiryDateWhenCleanupNotRequested() {
        User user = createUser("retention-user");
        Instant now = Instant.now();

        saveSession(user, "hash-live", now, now.plus(Duration.ofHours(1)));

        assertThat(userSessionRepository.deleteExpiredOrIdle(now, now.minus(IDLE_TIMEOUT))).isZero();
        assertThat(userSessionRepository.findAllByUser_Id(user.getId())).hasSize(1);
    }

    @Test
    void deletesAllSessionsOfUser() {
        User firstUser = createUser("deleted-sessions-user");
        User secondUser = createUser("retained-sessions-user");
        Instant now = Instant.now();

        saveSession(firstUser, "hash-a", now, now.plus(Duration.ofHours(1)));
        saveSession(firstUser, "hash-b", now, now.plus(Duration.ofHours(1)));
        saveSession(secondUser, "hash-c", now, now.plus(Duration.ofHours(1)));

        entityManager.flush();

        int deleted = userSessionRepository.deleteAllByUserId(firstUser.getId());

        entityManager.clear();

        assertThat(deleted).isEqualTo(2);
        assertThat(userSessionRepository.findAllByUser_Id(firstUser.getId())).isEmpty();
        assertThat(userSessionRepository.findAllByUser_Id(secondUser.getId())).hasSize(1);
    }

    @Test
    void rejectsDuplicateTokenHash() {
        User user = createUser("token-hash-user");
        saveSession(user, "hash-duplicate", Instant.now(), Instant.now().plusSeconds(3600));

        UserSession duplicate = new UserSession(user, "hash-duplicate", TOKEN_PREFIX, Instant.now(),
                Instant.now().plusSeconds(3600));

        assertThatThrownBy(() -> userSessionRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void cascadeDeletesSessionsWhenUserIsDeleted() {
        User user = createUser("cascade-session-user");
        saveSession(user, "hash-cascade", Instant.now(), Instant.now().plusSeconds(3600));
        UUID userId = user.getId();
        entityManager.flush();

        // Удаляем пользователя в обход JPA: проверяется каскад ON DELETE CASCADE в БД.
        jdbcTemplate.update("delete from users where id = ?", userId);
        entityManager.clear();

        assertThat(userSessionRepository.findAllByUser_Id(userId)).isEmpty();
    }

    private UserSession saveSession(User user, String tokenHash, Instant lastUsedAt, Instant expiresAt) {
        return userSessionRepository
                .saveAndFlush(new UserSession(user, tokenHash, TOKEN_PREFIX, lastUsedAt, expiresAt));
    }
}
