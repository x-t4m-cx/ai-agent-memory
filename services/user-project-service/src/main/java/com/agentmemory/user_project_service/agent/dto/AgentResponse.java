package com.agentmemory.user_project_service.agent.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Представление ИИ-агента в ответах API. Открытый API-ключ не передаётся.
 */
public class AgentResponse {

    private final UUID id;
    private final String name;
    private final String description;
    private final String apiKeyPrefix;
    private final Instant apiKeyCreatedAt;
    private final Instant createdAt;
    private final UUID ownerId;

    public AgentResponse(UUID id, String name, String description, String apiKeyPrefix, Instant apiKeyCreatedAt,
            Instant createdAt, UUID ownerId) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.apiKeyPrefix = apiKeyPrefix;
        this.apiKeyCreatedAt = apiKeyCreatedAt;
        this.createdAt = createdAt;
        this.ownerId = ownerId;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getApiKeyPrefix() {
        return apiKeyPrefix;
    }

    public Instant getApiKeyCreatedAt() {
        return apiKeyCreatedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getOwnerId() {
        return ownerId;
    }
}
