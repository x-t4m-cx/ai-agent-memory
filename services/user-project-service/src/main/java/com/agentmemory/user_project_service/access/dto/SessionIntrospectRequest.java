package com.agentmemory.user_project_service.access.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Запрос внутреннего API на проверку активности сессии пользователя.
 *
 * <p>
 * Токен сессии передаётся только в теле запроса и никогда не логируется.
 */
public class SessionIntrospectRequest {

    @NotNull(message = "Токен сессии обязателен")
    private String token;

    public SessionIntrospectRequest() {
    }

    public SessionIntrospectRequest(String token) {
        this.token = token;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }
}
