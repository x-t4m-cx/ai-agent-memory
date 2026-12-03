package com.agentmemory.user_project_service.agent.dto;

/**
 * Ответ на создание ИИ-агента.
 *
 * <p>
 * Открытый API-ключ возвращается ровно один раз — при создании агента; повторно получить его невозможно.
 */
public class AgentCreatedResponse {

    private final AgentResponse agent;
    private final String apiKey;

    public AgentCreatedResponse(AgentResponse agent, String apiKey) {
        this.agent = agent;
        this.apiKey = apiKey;
    }

    public AgentResponse getAgent() {
        return agent;
    }

    public String getApiKey() {
        return apiKey;
    }
}
