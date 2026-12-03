package com.agentmemory.user_project_service.common.exception;

/**
 * Запрошенный ресурс не найден (HTTP 404).
 */
public class ApiNotFoundException extends RuntimeException {

    public ApiNotFoundException(String message) {
        super(message);
    }

    public static ApiNotFoundException of(String entity, Object id) {
        return new ApiNotFoundException(entity + " с идентификатором " + id + " не найден");
    }
}
