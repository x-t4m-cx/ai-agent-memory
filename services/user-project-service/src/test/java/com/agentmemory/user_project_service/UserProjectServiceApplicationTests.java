package com.agentmemory.user_project_service;

import com.agentmemory.user_project_service.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;

/**
 * Проверка загрузки Spring-контекста на реальном PostgreSQL (Testcontainers).
 */
class UserProjectServiceApplicationTests extends AbstractPostgresIntegrationTest {

    @Test
    void contextLoads() {
    }
}
