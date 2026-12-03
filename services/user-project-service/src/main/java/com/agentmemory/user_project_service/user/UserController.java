package com.agentmemory.user_project_service.user;

import com.agentmemory.user_project_service.auth.dto.UserResponse;
import com.agentmemory.user_project_service.common.exception.ApiBadRequestException;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * REST-эндпоинты чтения пользователей.
 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * Возвращает список пользователей (только администратор).
     *
     * @param currentUser
     *            текущий пользователь
     * @param role
     *            необязательный фильтр по роли: ADMIN или DEVELOPER
     * @return список пользователей
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<UserResponse> list(@AuthenticationPrincipal AuthenticatedUser currentUser,
            @RequestParam(name = "role", required = false) String role) {
        return userService.listUsers(currentUser, parseRole(role));
    }

    /**
     * Возвращает пользователя администратору либо самому пользователю.
     *
     * @param id
     *            идентификатор пользователя
     * @param currentUser
     *            текущий пользователь
     * @return данные пользователя
     */
    @GetMapping("/{id}")
    public UserResponse get(@PathVariable("id") UUID id, @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return userService.getUser(id, currentUser);
    }

    private static RoleName parseRole(String role) {
        if (role == null || role.isBlank()) {
            return null;
        }
        try {
            return RoleName.valueOf(role.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiBadRequestException("Недопустимая роль: " + role);
        }
    }
}
