package com.agentmemory.user_project_service.common.exception;

/**
 * Некорректный запрос (HTTP 400).
 */
public class ApiBadRequestException extends RuntimeException {

    public ApiBadRequestException(String message) {
        super(message);
    }
}
