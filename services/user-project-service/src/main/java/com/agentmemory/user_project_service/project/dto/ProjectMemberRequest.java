package com.agentmemory.user_project_service.project.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Запрос на добавление участника в проект.
 */
public class ProjectMemberRequest {

    @NotNull(message = "Идентификатор пользователя обязателен")
    private UUID userId;

    public ProjectMemberRequest() {
    }

    public ProjectMemberRequest(UUID userId) {
        this.userId = userId;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }
}
