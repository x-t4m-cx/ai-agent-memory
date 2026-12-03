package com.agentmemory.user_project_service.agent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Запрос на создание ИИ-агента.
 */
public class AgentCreateRequest {

    @NotBlank(message = "Имя агента обязательно")
    @Size(min = 2, max = 120, message = "Имя агента должно содержать от 2 до 120 символов")
    private String name;

    @Size(max = 1000, message = "Описание агента не должно превышать 1000 символов")
    private String description;

    public AgentCreateRequest() {
    }

    public AgentCreateRequest(String name, String description) {
        this.name = name;
        this.description = description;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
