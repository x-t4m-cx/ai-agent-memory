package com.agentmemory.user_project_service.access.dto;

import java.util.UUID;

/**
 * Ответ внутреннего API на проверку доступа ИИ-агента к проекту.
 */
public class AgentAccessResponse {

    private final boolean allowed;
    private final UUID agentId;

    public AgentAccessResponse(boolean allowed, UUID agentId) {
        this.allowed = allowed;
        this.agentId = agentId;
    }

    public boolean isAllowed() {
        return allowed;
    }

    public UUID getAgentId() {
        return agentId;
    }
}
