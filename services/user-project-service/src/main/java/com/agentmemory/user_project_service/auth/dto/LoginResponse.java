package com.agentmemory.user_project_service.auth.dto;

import java.time.Instant;

/**
 * Ответ на успешный вход: открытый токен сессии и параметры её жизненного цикла.
 *
 * <p>
 * Токен возвращается клиенту только в этом ответе; в базе данных хранится исключительно его SHA-256-хэш.
 */
public class LoginResponse {

    /** Тип передаваемого токена, используемый в заголовке Authorization. */
    public static final String BEARER_TOKEN_TYPE = "Bearer";

    private String token;
    private String tokenType = BEARER_TOKEN_TYPE;
    private Instant expiresAt;
    private long idleTimeoutSeconds;
    private UserResponse user;

    public LoginResponse() {
    }

    public LoginResponse(String token, String tokenType, Instant expiresAt, long idleTimeoutSeconds,
            UserResponse user) {
        this.token = token;
        this.tokenType = tokenType;
        this.expiresAt = expiresAt;
        this.idleTimeoutSeconds = idleTimeoutSeconds;
        this.user = user;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public long getIdleTimeoutSeconds() {
        return idleTimeoutSeconds;
    }

    public void setIdleTimeoutSeconds(long idleTimeoutSeconds) {
        this.idleTimeoutSeconds = idleTimeoutSeconds;
    }

    public UserResponse getUser() {
        return user;
    }

    public void setUser(UserResponse user) {
        this.user = user;
    }
}
