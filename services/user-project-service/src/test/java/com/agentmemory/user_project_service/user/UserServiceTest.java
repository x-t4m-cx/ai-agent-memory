package com.agentmemory.user_project_service.user;

import com.agentmemory.user_project_service.auth.AuthFixtures;
import com.agentmemory.user_project_service.auth.dto.UserResponse;
import com.agentmemory.user_project_service.common.exception.ApiNotFoundException;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.UserRepository;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final UUID ADMIN_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID DEVELOPER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

    @Mock
    private UserRepository userRepository;

    private UserService userService;

    private AuthenticatedUser admin;

    private AuthenticatedUser developer;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository);
        admin = new AuthenticatedUser(ADMIN_ID, "admin", Set.of(RoleName.ADMIN));
        developer = new AuthenticatedUser(DEVELOPER_ID, "developer", Set.of(RoleName.DEVELOPER));
    }

    @Test
    void listUsersReturnsAllUsersSortedByLoginForAdmin() {
        User alice = AuthFixtures.user("alice", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        User bob = AuthFixtures.user("bob", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        when(userRepository.findAllByOrderByLoginAsc()).thenReturn(List.of(alice, bob));

        List<UserResponse> users = userService.listUsers(admin, null);

        assertThat(users).extracting(UserResponse::getLogin).containsExactly("alice", "bob");
        verify(userRepository, never()).findAllByRoles_Name(RoleName.DEVELOPER);
    }

    @Test
    void listUsersFiltersByRoleForAdmin() {
        User alice = AuthFixtures.user("alice", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        when(userRepository.findAllByRoles_Name(RoleName.DEVELOPER)).thenReturn(List.of(alice));

        List<UserResponse> users = userService.listUsers(admin, RoleName.DEVELOPER);

        assertThat(users).hasSize(1);
        assertThat(users.get(0).getRoles()).containsExactly(RoleName.DEVELOPER);
        verify(userRepository, never()).findAllByOrderByLoginAsc();
    }

    @Test
    void listUsersRejectsDeveloper() {
        assertThatThrownBy(() -> userService.listUsers(developer, null)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(userRepository);
    }

    @Test
    void listUsersRejectsMissingPrincipal() {
        assertThatThrownBy(() -> userService.listUsers(null, null)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(userRepository);
    }

    @Test
    void getUserReturnsOtherUserForAdmin() {
        User alice = AuthFixtures.user("alice", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        when(userRepository.findById(alice.getId())).thenReturn(Optional.of(alice));

        UserResponse response = userService.getUser(alice.getId(), admin);

        assertThat(response.getId()).isEqualTo(alice.getId());
        assertThat(response.getLogin()).isEqualTo("alice");
        assertThat(response.getEmail()).isEqualTo("alice@example.com");
        assertThat(response.getCreatedAt()).isEqualTo(AuthFixtures.CREATED_AT);
    }

    @Test
    void getUserReturnsOwnCardForDeveloper() {
        User alice = AuthFixtures.user("alice", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);
        AuthenticatedUser self = new AuthenticatedUser(alice.getId(), alice.getLogin(), Set.of(RoleName.DEVELOPER));
        when(userRepository.findById(alice.getId())).thenReturn(Optional.of(alice));

        assertThat(userService.getUser(alice.getId(), self).getLogin()).isEqualTo("alice");
    }

    @Test
    void getUserRejectsOtherUserForDeveloper() {
        User alice = AuthFixtures.user("alice", AuthFixtures.PASSWORD_HASH, RoleName.DEVELOPER);

        assertThatThrownBy(() -> userService.getUser(alice.getId(), developer))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(userRepository);
    }

    @Test
    void getUserThrowsNotFoundForMissingUser() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUser(userId, admin)).isInstanceOf(ApiNotFoundException.class)
                .hasMessageContaining(userId.toString());
    }

    @Test
    void getUserRejectsMissingPrincipal() {
        assertThatThrownBy(() -> userService.getUser(UUID.randomUUID(), null))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(userRepository);
    }

    @Test
    void listUsersMapsMultipleRoles() {
        User adminUser = AuthFixtures.user("root", AuthFixtures.PASSWORD_HASH, RoleName.ADMIN, RoleName.DEVELOPER);
        when(userRepository.findAllByOrderByLoginAsc()).thenReturn(List.of(adminUser));

        List<UserResponse> users = userService.listUsers(admin, null);

        assertThat(users).hasSize(1);
        assertThat(users.get(0).getRoles()).containsExactlyInAnyOrder(RoleName.ADMIN, RoleName.DEVELOPER);
    }
}
