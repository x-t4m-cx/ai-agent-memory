package com.agentmemory.user_project_service.auth;

import com.agentmemory.user_project_service.auth.dto.LoginRequest;
import com.agentmemory.user_project_service.auth.dto.RegisterRequest;
import com.agentmemory.user_project_service.auth.dto.UserResponse;
import com.agentmemory.user_project_service.common.exception.ApiBadRequestException;
import com.agentmemory.user_project_service.common.exception.ApiConflictException;
import com.agentmemory.user_project_service.common.exception.ApiNotFoundException;
import com.agentmemory.user_project_service.common.exception.ApiUnauthorizedException;
import com.agentmemory.user_project_service.entity.Role;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.RoleRepository;
import com.agentmemory.user_project_service.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String RAW_PASSWORD = "Str0ng!Passw0rd";
    private static final Instant EXPIRES_AT = Instant.parse("2026-01-01T22:00:00Z");

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private SessionService sessionService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        // Фиктивный хэш для выравнивания времени ответа вычисляется в конструкторе.
        when(passwordEncoder.encode(anyString())).thenReturn(AuthFixtures.PASSWORD_HASH);
        authService = new AuthService(userRepository, roleRepository, passwordEncoder, sessionService);
    }

    @Test
    void registerSavesUserWithArgon2idHashAndNormalizedOptionalFields() {
        RegisterRequest request = new RegisterRequest("john.doe", RAW_PASSWORD, RoleName.DEVELOPER, "  Иван Петров  ",
                " john@example.com ");
        when(roleRepository.findByName(RoleName.DEVELOPER))
                .thenReturn(Optional.of(AuthFixtures.role(RoleName.DEVELOPER)));
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(AuthFixtures.PASSWORD_HASH);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = authService.register(request);

        assertThat(response.getLogin()).isEqualTo("john.doe");
        assertThat(response.getFullName()).isEqualTo("Иван Петров");
        assertThat(response.getEmail()).isEqualTo("john@example.com");
        assertThat(response.getRoles()).containsExactly(RoleName.DEVELOPER);
        assertThat(response.isEnabled()).isTrue();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getLogin()).isEqualTo("john.doe");
        assertThat(saved.getPasswordHash()).isEqualTo(AuthFixtures.PASSWORD_HASH);
        assertThat(saved.getPasswordHash()).isNotEqualTo(RAW_PASSWORD).doesNotContain(RAW_PASSWORD);
        verify(passwordEncoder).encode(RAW_PASSWORD);
    }

    @Test
    void registerRejectsDuplicateLogin() {
        RegisterRequest request = new RegisterRequest("john.doe", RAW_PASSWORD, RoleName.DEVELOPER, null, null);
        when(userRepository.existsByLogin("john.doe")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request)).isInstanceOf(ApiConflictException.class)
                .hasMessageContaining("john.doe");
        verifyNoInteractions(roleRepository);
        verify(passwordEncoder, never()).encode(RAW_PASSWORD);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void registerAssignsAdminRole() {
        RegisterRequest request = new RegisterRequest("admin.one", RAW_PASSWORD, RoleName.ADMIN, null, null);
        when(roleRepository.findByName(RoleName.ADMIN)).thenReturn(Optional.of(AuthFixtures.role(RoleName.ADMIN)));
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(AuthFixtures.PASSWORD_HASH);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = authService.register(request);

        assertThat(response.getRoles()).containsExactly(RoleName.ADMIN);
        verify(roleRepository).findByName(RoleName.ADMIN);
    }

    @Test
    void registerAssignsDeveloperRole() {
        RegisterRequest request = new RegisterRequest("dev.one", RAW_PASSWORD, RoleName.DEVELOPER, null, null);
        when(roleRepository.findByName(RoleName.DEVELOPER))
                .thenReturn(Optional.of(AuthFixtures.role(RoleName.DEVELOPER)));
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(AuthFixtures.PASSWORD_HASH);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = authService.register(request);

        assertThat(response.getRoles()).containsExactly(RoleName.DEVELOPER);
        verify(roleRepository).findByName(RoleName.DEVELOPER);
    }

    @Test
    void registerRejectsUnknownRole() {
        RegisterRequest request = new RegisterRequest("admin.one", RAW_PASSWORD, RoleName.ADMIN, null, null);
        when(roleRepository.findByName(RoleName.ADMIN)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.register(request)).isInstanceOf(ApiBadRequestException.class)
                .hasMessageContaining("ADMIN");
        verify(userRepository, never()).save(any(User.class));
        verify(passwordEncoder, never()).encode(RAW_PASSWORD);
    }

    @Test
    void registerClearsBlankOptionalFields() {
        RegisterRequest request = new RegisterRequest("john.doe", RAW_PASSWORD, RoleName.DEVELOPER, "   ", "  ");
        when(roleRepository.findByName(RoleName.DEVELOPER))
                .thenReturn(Optional.of(AuthFixtures.role(RoleName.DEVELOPER)));
        when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(AuthFixtures.PASSWORD_HASH);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = authService.register(request);

        assertThat(response.getFullName()).isNull();
        assertThat(response.getEmail()).isNull();
    }

    @Test
    void loginReturnsSessionTokenForValidCredentials() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        when(userRepository.findByLogin("john.doe")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(RAW_PASSWORD, AuthFixtures.PASSWORD_HASH)).thenReturn(true);
        when(sessionService.create(user)).thenReturn(new SessionCreated("raw-session-token", EXPIRES_AT));

        LoginResult result = authService.login(new LoginRequest("john.doe", RAW_PASSWORD));

        assertThat(result.token()).isEqualTo("raw-session-token");
        assertThat(result.expiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(result.user().getLogin()).isEqualTo("john.doe");
        assertThat(result.user().getRoles()).containsExactly(RoleName.DEVELOPER);
        verify(sessionService).create(user);
    }

    @Test
    void loginRejectsWrongPassword() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        when(userRepository.findByLogin("john.doe")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(RAW_PASSWORD, AuthFixtures.PASSWORD_HASH)).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("john.doe", RAW_PASSWORD)))
                .isInstanceOf(ApiUnauthorizedException.class).hasMessage("Неверный логин или пароль");
        verify(sessionService, never()).create(any(User.class));
    }

    @Test
    void loginRejectsDisabledUserWithPasswordCheck() {
        User user = AuthFixtures
                .disabled(AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER));
        when(userRepository.findByLogin("john.doe")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(RAW_PASSWORD, AuthFixtures.PASSWORD_HASH)).thenReturn(true);

        assertThatThrownBy(() -> authService.login(new LoginRequest("john.doe", RAW_PASSWORD)))
                .isInstanceOf(ApiUnauthorizedException.class).hasMessage("Неверный логин или пароль");
        verify(passwordEncoder).matches(RAW_PASSWORD, AuthFixtures.PASSWORD_HASH);
        verify(sessionService, never()).create(any(User.class));
    }

    @Test
    void loginRejectsUnknownLoginWithDummyPasswordCheck() {
        when(userRepository.findByLogin("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("ghost", RAW_PASSWORD)))
                .isInstanceOf(ApiUnauthorizedException.class).hasMessage("Неверный логин или пароль");
        // Проверка по фиктивному хэшу обязательна: она выравнивает время ответа.
        verify(passwordEncoder).matches(RAW_PASSWORD, AuthFixtures.PASSWORD_HASH);
        verifyNoInteractions(sessionService);
    }

    @Test
    void logoutRevokesSessionToken() {
        authService.logout("raw-session-token");

        verify(sessionService).revoke("raw-session-token");
    }

    @Test
    void getCurrentUserReturnsUserWithoutSecretFields() {
        User user = AuthFixtures.user("john.doe", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        UserResponse response = authService.getCurrentUser(user.getId());

        assertThat(response.getId()).isEqualTo(user.getId());
        assertThat(response.getLogin()).isEqualTo("john.doe");
        assertThat(response.getRoles()).containsExactly(RoleName.DEVELOPER);
    }

    @Test
    void getCurrentUserThrowsNotFoundForUnknownId() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.getCurrentUser(userId)).isInstanceOf(ApiNotFoundException.class)
                .hasMessageContaining(userId.toString());
    }

    @Test
    void roleEntityExposesNameForMapper() {
        Role role = AuthFixtures.role(RoleName.ADMIN);

        assertThat(role.getName()).isEqualTo(RoleName.ADMIN);
        assertThat(role.getId()).isEqualTo(Role.ADMIN_ROLE_ID);
    }
}
