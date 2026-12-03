package com.agentmemory.user_project_service.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Запрос на создание или обновление проекта.
 */
public class ProjectRequest {

    @NotBlank(message = "Название проекта обязательно")
    @Size(min = 2, max = 120, message = "Название проекта должно содержать от 2 до 120 символов")
    private String name;

    @Size(max = 2000, message = "Описание проекта не должно превышать 2000 символов")
    private String description;

    public ProjectRequest() {
    }

    public ProjectRequest(String name, String description) {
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
