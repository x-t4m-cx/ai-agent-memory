package com.agentmemory.user_project_service.auth;

import java.time.Instant;

/**
 * Результат создания сессии.
 *
 * <p>
 * Содержит открытый токен, который возвращается клиенту один раз, и момент абсолютного истечения сессии.
 *
 * @param rawToken
 *            открытый токен сессии
 * @param expiresAt
 *            момент абсолютного истечения сессии
 */
public record SessionCreated(String rawToken, Instant expiresAt) {
}
