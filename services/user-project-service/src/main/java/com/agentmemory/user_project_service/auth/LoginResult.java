package com.agentmemory.user_project_service.auth;

import com.agentmemory.user_project_service.auth.dto.UserResponse;

import java.time.Instant;

/**
 * Результат успешного входа в систему.
 *
 * @param token
 *            открытый токен сессии
 * @param expiresAt
 *            момент абсолютного истечения сессии
 * @param user
 *            данные вошедшего пользователя
 */
public record LoginResult(String token, Instant expiresAt, UserResponse user) {
}
