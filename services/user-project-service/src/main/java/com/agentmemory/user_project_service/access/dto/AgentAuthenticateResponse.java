package com.agentmemory.user_project_service.access.dto;

import java.util.List;
import java.util.UUID;

/**
 * Ответ внутреннего API на аутентификацию ИИ-агента.
 *
 * <p>
 * Содержит только безопасные сведения: идентификатор, имя агента и список проектов, к которым он привязан. API-ключ в
 * ответ не включается.
 */
public class AgentAuthenticateResponse {

    private final boolean active;
    private final UUID agentId;
    private final String name;
    private final List<UUID> projectIds;

    public AgentAuthenticateResponse(boolean active, UUID agentId, String name, List<UUID> projectIds) {
        this.active = active;
        this.agentId = agentId;
        this.name = name;
        this.projectIds = List.copyOf(projectIds);
    }

    /**
     * Возвращает ответ для неаутентифицированного агента.
     *
     * @return неактивный ответ без идентификатора
     */
    public static AgentAuthenticateResponse inactive() {
        return new AgentAuthenticateResponse(false, null, null, List.of());
    }

    public boolean isActive() {
        return active;
    }

    public UUID getAgentId() {
        return agentId;
    }

    public String getName() {
        return name;
    }

    public List<UUID> getProjectIds() {
        return projectIds;
    }
}
