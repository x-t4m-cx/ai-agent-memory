package com.agentmemory.user_project_service.access.dto;

/**
 * Ответ внутреннего API на проверку доступа пользователя к проекту.
 */
public class AccessCheckResponse {

    private final boolean allowed;

    public AccessCheckResponse(boolean allowed) {
        this.allowed = allowed;
    }

    public boolean isAllowed() {
        return allowed;
    }
}
