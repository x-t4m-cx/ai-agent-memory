package com.agentmemory.user_project_service.access.dto;

import java.util.List;
import java.util.UUID;

/**
 * Ответ внутреннего API с результатом проверки активности сессии пользователя.
 */
public class SessionIntrospectResponse {

    private final boolean active;
    private final UUID userId;
    private final String login;
    private final List<String> roles;

    public SessionIntrospectResponse(boolean active, UUID userId, String login, List<String> roles) {
        this.active = active;
        this.userId = userId;
        this.login = login;
        this.roles = List.copyOf(roles);
    }

    /**
     * Возвращает ответ для неизвестной, истёкшей или отозванной сессии.
     *
     * @return неактивный ответ без данных пользователя
     */
    public static SessionIntrospectResponse inactive() {
        return new SessionIntrospectResponse(false, null, null, List.of());
    }

    public boolean isActive() {
        return active;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getLogin() {
        return login;
    }

    public List<String> getRoles() {
        return roles;
    }
}
