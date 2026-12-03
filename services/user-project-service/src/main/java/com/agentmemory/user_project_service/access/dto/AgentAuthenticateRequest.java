package com.agentmemory.user_project_service.access.dto;

/**
 * Запрос внутреннего API на аутентификацию ИИ-агента по API-ключу.
 */
public class AgentAuthenticateRequest {

    private String apiKey;

    public AgentAuthenticateRequest() {
    }

    public AgentAuthenticateRequest(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }
}
