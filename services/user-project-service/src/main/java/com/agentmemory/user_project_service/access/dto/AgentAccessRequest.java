package com.agentmemory.user_project_service.access.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Запрос внутреннего API: может ли ИИ-агент работать с проектом.
 *
 * <p>
 * API-ключ передаётся только в теле запроса и никогда не логируется.
 */
public class AgentAccessRequest {

    private String apiKey;

    @NotNull(message = "Идентификатор проекта обязателен")
    private UUID projectId;

    public AgentAccessRequest() {
    }

    public AgentAccessRequest(String apiKey, UUID projectId) {
        this.apiKey = apiKey;
        this.projectId = projectId;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public void setProjectId(UUID projectId) {
        this.projectId = projectId;
    }
}
