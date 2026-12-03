package com.agentmemory.user_project_service.auth;

import com.agentmemory.user_project_service.config.SecurityProperties;
import com.agentmemory.user_project_service.entity.Role;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.UserSession;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.UserSessionRepository;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import com.agentmemory.user_project_service.security.SessionAuthenticator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Управление серверными сессиями пользователей.
 *
 * <p>
 * Создаёт случайные токены (не менее 32 байт {@link SecureRandom}) и хранит в базе данных только их SHA-256-хэш и
 * короткий префикс. Проверяет сессию по абсолютному сроку жизни и периоду неактивности, обновляя время последнего
 * использования не чаще настроенного интервала.
 */
@Service
public class SessionService implements SessionAuthenticator {

    private static final Logger LOGGER = LoggerFactory.getLogger(SessionService.class);

    private static final String CLEANUP_SCHEDULE = "${app.security.session-cleanup-interval:300000}";

    private final UserSessionRepository userSessionRepository;
    private final SecurityProperties securityProperties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public SessionService(UserSessionRepository userSessionRepository, SecurityProperties securityProperties,
            Clock clock) {
        this.userSessionRepository = userSessionRepository;
        this.securityProperties = securityProperties;
        this.clock = clock;
    }

    /**
     * Создаёт новую сессию пользователя.
     *
     * @param user
     *            пользователь, для которого создаётся сессия
     * @return открытый токен и момент абсолютного истечения сессии
     */
    @Transactional
    public SessionCreated create(User user) {
        Instant now = clock.instant();
        String rawToken = SessionTokens.generate(secureRandom);
        UserSession session = new UserSession(user, SessionTokens.hash(rawToken),
                SessionTokens.prefix(rawToken, securityProperties.getTokenPrefixLength()), now,
                now.plus(securityProperties.getSessionAbsoluteTimeout()));
        userSessionRepository.save(session);
        return new SessionCreated(rawToken, session.getExpiresAt());
    }

    /**
     * Проверяет токен сессии и при необходимости обновляет время последней активности.
     *
     * @param rawToken
     *            токен из заголовка Authorization без префикса Bearer
     * @return аутентифицированный пользователь либо пустой Optional, если сессия неизвестна, отозвана, неактивна или
     *         пользователь отключён
     */
    @Override
    @Transactional
    public Optional<AuthenticatedUser> authenticate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        Optional<UserSession> found = userSessionRepository.findByTokenHash(SessionTokens.hash(rawToken));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        UserSession session = found.get();
        Instant now = clock.instant();
        if (!session.isActive(now, securityProperties.getSessionIdleTimeout())) {
            return Optional.empty();
        }
        User user = session.getUser();
        if (!user.isEnabled()) {
            return Optional.empty();
        }
        if (!now.isBefore(session.getLastUsedAt().plus(securityProperties.getSessionTouchInterval()))) {
            session.touch(now);
            userSessionRepository.save(session);
        }
        return Optional.of(new AuthenticatedUser(user.getId(), user.getLogin(), rolesOf(user)));
    }

    /**
     * Отзывает сессию по открытому токену. Повторный вызов идемпотентен.
     *
     * @param rawToken
     *            открытый токен сессии
     */
    @Transactional
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        userSessionRepository.findByTokenHash(SessionTokens.hash(rawToken)).ifPresent(session -> {
            if (session.getRevokedAt() == null) {
                session.revoke(clock.instant());
                userSessionRepository.save(session);
            }
        });
    }

    /**
     * Удаляет истёкшие, отозванные и простаивающие сессии.
     */
    @Scheduled(fixedDelayString = CLEANUP_SCHEDULE)
    @Transactional
    public void cleanupExpiredSessions() {
        Instant now = clock.instant();
        Instant idleThreshold = now.minus(securityProperties.getSessionIdleTimeout());
        int removed = userSessionRepository.deleteExpiredOrIdle(now, idleThreshold);
        if (removed > 0) {
            LOGGER.info("Удалено завершённых или простаивающих сессий: {}", removed);
        }
    }

    private static Set<RoleName> rolesOf(User user) {
        Set<RoleName> roles = EnumSet.noneOf(RoleName.class);
        for (Role role : user.getRoles()) {
            roles.add(role.getName());
        }
        return roles;
    }
}
