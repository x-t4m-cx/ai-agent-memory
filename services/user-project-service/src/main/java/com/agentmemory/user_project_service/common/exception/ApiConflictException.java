package com.agentmemory.user_project_service.common.exception;

/**
 * Конфликт с текущим состоянием ресурса (HTTP 409).
 */
public class ApiConflictException extends RuntimeException {

    public ApiConflictException(String message) {
        super(message);
    }
}
