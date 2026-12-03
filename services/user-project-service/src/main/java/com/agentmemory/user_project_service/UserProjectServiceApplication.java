package com.agentmemory.user_project_service;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Точка входа сервиса управления пользователями, проектами и доступом к памяти.
 *
 * <p>
 * Стандартный in-memory {@code UserDetailsService} отключён: аутентификация выполняется собственными Bearer-фильтрами,
 * а сервисные учётные записи не должны создаваться автоматически.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
@EnableScheduling
public class UserProjectServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserProjectServiceApplication.class, args);
    }
}
