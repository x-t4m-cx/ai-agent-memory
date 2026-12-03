package com.agentmemory.user_project_service.security;

import com.agentmemory.user_project_service.entity.enums.RoleName;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.security.Principal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Аутентифицированный пользователь, установленный в SecurityContext.
 */
public final class AuthenticatedUser implements Principal {

    private final UUID id;
    private final String login;
    private final Set<RoleName> roles;

    public AuthenticatedUser(UUID id, String login, Set<RoleName> roles) {
        this.id = id;
        this.login = login;
        this.roles = Set.copyOf(roles);
    }

    public UUID getId() {
        return id;
    }

    public String getLogin() {
        return login;
    }

    public Set<RoleName> getRoles() {
        return roles;
    }

    public boolean isAdmin() {
        return roles.contains(RoleName.ADMIN);
    }

    public boolean isDeveloper() {
        return roles.contains(RoleName.DEVELOPER);
    }

    public List<GrantedAuthority> getAuthorities() {
        return roles.stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role.name()))
                .collect(Collectors.toUnmodifiableList());
    }

    @Override
    public String getName() {
        return login;
    }
}
