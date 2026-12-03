package com.agentmemory.user_project_service.auth;

import com.agentmemory.user_project_service.auth.dto.LoginRequest;
import com.agentmemory.user_project_service.auth.dto.LoginResponse;
import com.agentmemory.user_project_service.auth.dto.RegisterRequest;
import com.agentmemory.user_project_service.auth.dto.UserResponse;
import com.agentmemory.user_project_service.common.exception.ApiUnauthorizedException;
import com.agentmemory.user_project_service.config.SecurityProperties;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST-эндпоинты регистрации, входа, выхода и получения текущего пользователя.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthService authService;
    private final SecurityProperties securityProperties;

    public AuthController(AuthService authService, SecurityProperties securityProperties) {
        this.authService = authService;
        this.securityProperties = securityProperties;
    }

    /**
     * Регистрирует нового пользователя.
     *
     * @param request
     *            данные регистрации
     * @return созданный пользователь
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    /**
     * Выполняет вход и возвращает токен сессии.
     *
     * @param request
     *            логин и пароль
     * @return токен сессии и данные пользователя
     */
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        LoginResult result = authService.login(request);
        return new LoginResponse(result.token(), LoginResponse.BEARER_TOKEN_TYPE, result.expiresAt(),
                securityProperties.getSessionIdleTimeout().toSeconds(), result.user());
    }

    /**
     * Завершает текущую сессию. Повторный выход идемпотентен.
     *
     * @param authorization
     *            заголовок Authorization с Bearer-токеном
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        authService.logout(extractToken(authorization));
    }

    /**
     * Возвращает данные текущего пользователя.
     *
     * @param currentUser
     *            аутентифицированный пользователь из SecurityContext
     * @return данные текущего пользователя
     */
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal AuthenticatedUser currentUser) {
        if (currentUser == null) {
            throw new ApiUnauthorizedException("Требуется аутентификация");
        }
        return authService.getCurrentUser(currentUser.getId());
    }

    private static String extractToken(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            throw new ApiUnauthorizedException("Требуется заголовок Authorization с Bearer-токеном");
        }
        String token = authorization.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            throw new ApiUnauthorizedException("Токен сессии отсутствует в заголовке Authorization");
        }
        return token;
    }
}
