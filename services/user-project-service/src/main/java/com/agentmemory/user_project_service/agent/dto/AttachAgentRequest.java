package com.agentmemory.user_project_service.agent.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Запрос на привязку ИИ-агента к проекту.
 */
public class AttachAgentRequest {

    @NotNull(message = "Идентификатор агента обязателен")
    private UUID agentId;

    public AttachAgentRequest() {
    }

    public AttachAgentRequest(UUID agentId) {
        this.agentId = agentId;
    }

    public UUID getAgentId() {
        return agentId;
    }

    public void setAgentId(UUID agentId) {
        this.agentId = agentId;
    }
}
