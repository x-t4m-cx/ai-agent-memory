package com.agentmemory.user_project_service.security;

import java.util.Optional;

/**
 * Проверка токена пользовательской сессии.
 *
 * <p>
 * Реализация обновляет время последней активности сессии с учётом настроенного интервала, поэтому вызывается на каждом
 * аутентифицированном запросе.
 */
public interface SessionAuthenticator {

    /**
     * Проверяет токен сессии.
     *
     * @param rawToken
     *            токен из заголовка Authorization без префикса Bearer
     * @return аутентифицированный пользователь либо пустой Optional, если сессия неизвестна, истекла, отозвана или
     *         неактивна
     */
    Optional<AuthenticatedUser> authenticate(String rawToken);
}
