package com.agentmemory.user_project_service.user;

import com.agentmemory.user_project_service.auth.UserMapper;
import com.agentmemory.user_project_service.auth.dto.UserResponse;
import com.agentmemory.user_project_service.common.exception.ApiNotFoundException;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.UserRepository;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Чтение пользователей: административный список и карточка пользователя.
 *
 * <p>
 * Проверки прав дублируются в сервисе, чтобы они не зависели только от конфигурации веб-слоя.
 */
@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Возвращает пользователей, отсортированных по логину.
     *
     * @param currentUser
     *            текущий пользователь; требуется роль ADMIN
     * @param role
     *            необязательный фильтр по роли
     * @return список пользователей
     * @throws AccessDeniedException
     *             если текущий пользователь не администратор
     */
    @Transactional(readOnly = true)
    public List<UserResponse> listUsers(AuthenticatedUser currentUser, RoleName role) {
        requireAdmin(currentUser);
        List<User> users = role == null
                ? userRepository.findAllByOrderByLoginAsc()
                : userRepository.findAllByRoles_Name(role);
        return users.stream().map(UserMapper::toResponse).toList();
    }

    /**
     * Возвращает пользователя администратору либо самому пользователю.
     *
     * @param userId
     *            идентификатор запрашиваемого пользователя
     * @param currentUser
     *            текущий пользователь
     * @return данные пользователя
     * @throws AccessDeniedException
     *             если пользователь не администратор и запрашивает чужую карточку
     * @throws ApiNotFoundException
     *             если пользователь не найден
     */
    @Transactional(readOnly = true)
    public UserResponse getUser(UUID userId, AuthenticatedUser currentUser) {
        if (currentUser == null) {
            throw new AccessDeniedException("Требуется аутентификация");
        }
        if (!currentUser.isAdmin() && !currentUser.getId().equals(userId)) {
            throw new AccessDeniedException("Недостаточно прав для просмотра пользователя");
        }
        User user = userRepository.findById(userId).orElseThrow(() -> ApiNotFoundException.of("Пользователь", userId));
        return UserMapper.toResponse(user);
    }

    private static void requireAdmin(AuthenticatedUser currentUser) {
        if (currentUser == null || !currentUser.isAdmin()) {
            throw new AccessDeniedException("Операция доступна только администратору");
        }
    }
}
