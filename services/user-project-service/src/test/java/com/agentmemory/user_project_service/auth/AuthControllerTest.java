package com.agentmemory.user_project_service.auth;

import com.agentmemory.user_project_service.auth.dto.LoginRequest;
import com.agentmemory.user_project_service.auth.dto.LoginResponse;
import com.agentmemory.user_project_service.auth.dto.RegisterRequest;
import com.agentmemory.user_project_service.auth.dto.UserResponse;
import com.agentmemory.user_project_service.common.exception.ApiUnauthorizedException;
import com.agentmemory.user_project_service.config.SecurityProperties;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private static final Instant EXPIRES_AT = Instant.parse("2026-01-01T22:00:00Z");

    @Mock
    private AuthService authService;

    private AuthController authController;

    @BeforeEach
    void setUp() {
        SecurityProperties securityProperties = new SecurityProperties();
        securityProperties.setSessionIdleTimeout(Duration.ofMinutes(30));
        authController = new AuthController(authService, securityProperties);
    }

    @Test
    void registerDelegatesToService() {
        RegisterRequest request = new RegisterRequest("john.doe", "Str0ng!Passw0rd", RoleName.DEVELOPER, null, null);
        UserResponse response = new UserResponse();
        response.setLogin("john.doe");
        when(authService.register(request)).thenReturn(response);

        assertThat(authController.register(request)).isSameAs(response);
    }

    @Test
    void loginMapsResultToLoginResponse() {
        UserResponse user = new UserResponse();
        user.setLogin("john.doe");
        when(authService.login(any(LoginRequest.class)))
                .thenReturn(new LoginResult("raw-session-token", EXPIRES_AT, user));

        LoginResponse response = authController.login(new LoginRequest("john.doe", "Str0ng!Passw0rd"));

        assertThat(response.getToken()).isEqualTo("raw-session-token");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getExpiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(response.getIdleTimeoutSeconds()).isEqualTo(1800);
        assertThat(response.getUser()).isSameAs(user);
    }

    @Test
    void logoutExtractsBearerToken() {
        authController.logout("Bearer raw-session-token");

        verify(authService).logout("raw-session-token");
    }

    @Test
    void logoutRejectsMissingAuthorizationHeader() {
        assertThatThrownBy(() -> authController.logout(null)).isInstanceOf(ApiUnauthorizedException.class);
        verify(authService, never()).logout(any());
    }

    @Test
    void logoutRejectsNonBearerAuthorizationHeader() {
        assertThatThrownBy(() -> authController.logout("Basic dXNlcjpwYXNz"))
                .isInstanceOf(ApiUnauthorizedException.class);
        verify(authService, never()).logout(any());
    }

    @Test
    void logoutRejectsEmptyBearerToken() {
        assertThatThrownBy(() -> authController.logout("Bearer    ")).isInstanceOf(ApiUnauthorizedException.class);
        verify(authService, never()).logout(any());
    }

    @Test
    void meReturnsCurrentUserData() {
        UUID userId = UUID.randomUUID();
        AuthenticatedUser currentUser = new AuthenticatedUser(userId, "john.doe", Set.of(RoleName.DEVELOPER));
        UserResponse response = new UserResponse();
        response.setId(userId);
        when(authService.getCurrentUser(userId)).thenReturn(response);

        assertThat(authController.me(currentUser)).isSameAs(response);
    }

    @Test
    void meRejectsMissingPrincipal() {
        assertThatThrownBy(() -> authController.me(null)).isInstanceOf(ApiUnauthorizedException.class);
    }
}
