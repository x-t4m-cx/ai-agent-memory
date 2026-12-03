package com.agentmemory.user_project_service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Параметры служебного (межсервисного) API проверки доступа.
 */
@ConfigurationProperties(prefix = "app.internal")
public class InternalApiProperties {

    /**
     * Общий секрет для вызовов внутреннего API другими микросервисами.
     *
     * <p>
     * Если значение пустое, внутренний API отключён и всегда отвечает 401.
     */
    private String apiKey = "";

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
