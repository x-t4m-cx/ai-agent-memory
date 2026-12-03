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
import com.agentmemory.user_project_service.repository.RoleRepository;
import com.agentmemory.user_project_service.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Регистрация пользователей, вход по логину и паролю и выход из системы.
 *
 * <p>
 * Пароли хэшируются Argon2id через {@link PasswordEncoder} и никогда не сохраняются и не логируются в открытом виде.
 */
@Service
public class AuthService {

    private static final String INVALID_CREDENTIALS = "Неверный логин или пароль";

    /**
     * Фиктивный Argon2id-хэш для выравнивания времени ответа на неизвестный логин.
     *
     * <p>
     * Проверка {@link PasswordEncoder#matches} по этому хэшу занимает столько же времени, сколько проверка пароля
     * существующего пользователя, поэтому по времени ответа нельзя определить, зарегистрирован ли логин (защита от user
     * enumeration).
     */
    private final String dummyPasswordHash;

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository, PasswordEncoder passwordEncoder,
            SessionService sessionService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.sessionService = sessionService;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-placeholder-password-" + UUID.randomUUID());
    }

    /**
     * Регистрирует нового пользователя с указанной ролью.
     *
     * @param request
     *            данные регистрации
     * @return созданный пользователь без секретных полей
     * @throws ApiConflictException
     *             если логин уже занят
     * @throws ApiBadRequestException
     *             если запрошенная роль отсутствует в справочнике
     */
    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (userRepository.existsByLogin(request.getLogin())) {
            throw new ApiConflictException("Пользователь с логином " + request.getLogin() + " уже существует");
        }
        Role role = roleRepository.findByName(request.getRole())
                .orElseThrow(() -> new ApiBadRequestException("Роль " + request.getRole() + " не настроена"));
        User user = new User(request.getLogin(), passwordEncoder.encode(request.getPassword()),
                trimToNull(request.getFullName()), trimToNull(request.getEmail()));
        user.addRole(role);
        return UserMapper.toResponse(userRepository.save(user));
    }

    /**
     * Проверяет учётные данные и создаёт новую сессию.
     *
     * @param request
     *            логин и пароль
     * @return токен сессии, срок её действия и данные пользователя
     * @throws ApiUnauthorizedException
     *             если логин неизвестен, пароль неверен или пользователь отключён
     */
    @Transactional
    public LoginResult login(LoginRequest request) {
        Optional<User> found = userRepository.findByLogin(request.getLogin());
        if (found.isEmpty()) {
            // Проверка по фиктивному хэшу выравнивает время ответа для неизвестного логина.
            passwordEncoder.matches(request.getPassword(), dummyPasswordHash);
            throw new ApiUnauthorizedException(INVALID_CREDENTIALS);
        }
        User user = found.get();
        boolean passwordMatches = passwordEncoder.matches(request.getPassword(), user.getPasswordHash());
        if (!user.isEnabled() || !passwordMatches) {
            throw new ApiUnauthorizedException(INVALID_CREDENTIALS);
        }
        SessionCreated session = sessionService.create(user);
        return new LoginResult(session.rawToken(), session.expiresAt(), UserMapper.toResponse(user));
    }

    /**
     * Завершает сессию по открытому токену. Повторный вызов идемпотентен.
     *
     * @param rawToken
     *            открытый токен сессии
     */
    @Transactional
    public void logout(String rawToken) {
        sessionService.revoke(rawToken);
    }

    /**
     * Возвращает данные текущего пользователя.
     *
     * @param userId
     *            идентификатор пользователя
     * @return данные пользователя без секретных полей
     * @throws ApiNotFoundException
     *             если пользователь не найден
     */
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> ApiNotFoundException.of("Пользователь", userId));
        return UserMapper.toResponse(user);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
