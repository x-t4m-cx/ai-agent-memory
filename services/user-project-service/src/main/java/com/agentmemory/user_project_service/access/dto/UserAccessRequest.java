package com.agentmemory.user_project_service.access.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Запрос внутреннего API: может ли пользователь работать с проектом.
 */
public class UserAccessRequest {

    @NotNull(message = "Идентификатор пользователя обязателен")
    private UUID userId;

    @NotNull(message = "Идентификатор проекта обязателен")
    private UUID projectId;

    public UserAccessRequest() {
    }

    public UserAccessRequest(UUID userId, UUID projectId) {
        this.userId = userId;
        this.projectId = projectId;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public void setProjectId(UUID projectId) {
        this.projectId = projectId;
    }
}
