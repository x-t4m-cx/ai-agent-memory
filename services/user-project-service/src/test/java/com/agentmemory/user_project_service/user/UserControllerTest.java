package com.agentmemory.user_project_service.user;

import com.agentmemory.user_project_service.auth.dto.UserResponse;
import com.agentmemory.user_project_service.common.exception.ApiBadRequestException;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    @Mock
    private UserService userService;

    private UserController userController;

    private AuthenticatedUser admin;

    @BeforeEach
    void setUp() {
        userController = new UserController(userService);
        admin = new AuthenticatedUser(UUID.randomUUID(), "admin", Set.of(RoleName.ADMIN));
    }

    @Test
    void listWithoutRolePassesNullFilter() {
        UserResponse response = new UserResponse();
        response.setLogin("alice");
        when(userService.listUsers(admin, null)).thenReturn(List.of(response));

        List<UserResponse> users = userController.list(admin, null);

        assertThat(users).containsExactly(response);
        verify(userService).listUsers(admin, null);
    }

    @Test
    void listParsesRoleIgnoringCaseAndSpaces() {
        userController.list(admin, " developer ");

        verify(userService).listUsers(admin, RoleName.DEVELOPER);
    }

    @Test
    void listBlankRoleTreatedAsAbsent() {
        userController.list(admin, "   ");

        verify(userService).listUsers(admin, null);
    }

    @Test
    void listRejectsUnknownRole() {
        assertThatThrownBy(() -> userController.list(admin, "AUDITOR")).isInstanceOf(ApiBadRequestException.class)
                .hasMessageContaining("AUDITOR");
        verifyNoInteractions(userService);
    }

    @Test
    void getDelegatesToService() {
        UUID userId = UUID.randomUUID();
        UserResponse response = new UserResponse();
        response.setId(userId);
        when(userService.getUser(userId, admin)).thenReturn(response);

        assertThat(userController.get(userId, admin)).isSameAs(response);
    }
}
