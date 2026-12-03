package com.agentmemory.user_project_service.common.exception;

/**
 * Ошибка аутентификации (HTTP 401).
 */
public class ApiUnauthorizedException extends RuntimeException {

    public ApiUnauthorizedException(String message) {
        super(message);
    }
}
