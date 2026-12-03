package com.agentmemory.user_project_service.access;

import com.agentmemory.user_project_service.entity.Agent;
import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.ProjectMember;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.AgentProjectRepository;
import com.agentmemory.user_project_service.repository.AgentRepository;
import com.agentmemory.user_project_service.repository.ProjectMemberRepository;
import com.agentmemory.user_project_service.repository.ProjectRepository;
import com.agentmemory.user_project_service.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Сервис проверки доступа пользователей и ИИ-агентов к проектам.
 *
 * <p>
 * Используется внутренним API: другие сервисы уточняют права пользователя или агента перед доступом к данным
 * долговременной памяти.
 */
@Service
@Transactional(readOnly = true)
public class AccessControlService {

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final AgentRepository agentRepository;
    private final AgentProjectRepository agentProjectRepository;

    public AccessControlService(UserRepository userRepository, ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository, AgentRepository agentRepository,
            AgentProjectRepository agentProjectRepository) {
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.agentRepository = agentRepository;
        this.agentProjectRepository = agentProjectRepository;
    }

    /**
     * Проверяет, доступен ли проект пользователю.
     *
     * <p>
     * Администратору доступен любой существующий проект, разработчику — только проект, в котором он состоит участником.
     * Отключённому пользователю доступ не предоставляется.
     *
     * @param userId
     *            идентификатор пользователя
     * @param projectId
     *            идентификатор проекта
     * @return {@code true}, если доступ разрешён
     */
    public boolean canUserAccessProject(UUID userId, UUID projectId) {
        if (userId == null || projectId == null) {
            return false;
        }
        Optional<User> user = userRepository.findById(userId);
        if (user.isEmpty()) {
            return false;
        }
        if (!user.get().isEnabled()) {
            return false;
        }
        if (user.get().hasRole(RoleName.ADMIN)) {
            return projectRepository.existsById(projectId);
        }
        return projectMemberRepository.existsByProject_IdAndUser_Id(projectId, userId);
    }

    /**
     * Аутентифицирует ИИ-агента по открытому API-ключу.
     *
     * <p>
     * Ключ хэшируется SHA-256 и сравнивается с сохранённым хэшем за постоянное время; отозванные ключи и ключи агентов,
     * владелец которых отключён, не проходят проверку.
     *
     * @param rawApiKey
     *            открытый API-ключ из запроса
     * @return идентификатор активного агента либо пустой Optional
     */
    public Optional<UUID> authenticateAgent(String rawApiKey) {
        if (rawApiKey == null || rawApiKey.isBlank()) {
            return Optional.empty();
        }
        String hash = ApiKeySupport.sha256Hex(rawApiKey);
        return agentRepository.findByApiKeyHash(hash)
                .filter(agent -> ApiKeySupport.constantTimeEquals(agent.getApiKeyHash(), hash))
                .filter(Agent::isApiKeyActive).filter(AccessControlService::isOwnerEnabled).map(Agent::getId);
    }

    /**
     * Проверяет, может ли активный ИИ-агент работать с проектом.
     *
     * @param agentId
     *            идентификатор агента
     * @param projectId
     *            идентификатор проекта
     * @return {@code true}, если ключ агента активен, владелец агента не отключён и агент привязан к проекту
     */
    public boolean canAgentAccessProject(UUID agentId, UUID projectId) {
        if (agentId == null || projectId == null) {
            return false;
        }
        return agentRepository.findById(agentId).filter(Agent::isApiKeyActive)
                .filter(AccessControlService::isOwnerEnabled)
                .map(agent -> agentProjectRepository.existsByAgent_IdAndProject_Id(agentId, projectId)).orElse(false);
    }

    /**
     * Возвращает идентификаторы проектов, доступных пользователю.
     *
     * @param userId
     *            идентификатор пользователя
     * @return идентификаторы доступных проектов либо пустой список
     */
    public List<UUID> listAccessibleProjectIds(UUID userId) {
        if (userId == null) {
            return List.of();
        }
        Optional<User> user = userRepository.findById(userId);
        if (user.isEmpty()) {
            return List.of();
        }
        if (!user.get().isEnabled()) {
            return List.of();
        }
        if (user.get().hasRole(RoleName.ADMIN)) {
            return projectRepository.findAllByOrderByCreatedAtDesc().stream().map(Project::getId).toList();
        }
        return projectMemberRepository.findAllByUser_Id(userId).stream().map(ProjectMember::getProject)
                .map(Project::getId).toList();
    }

    private static boolean isOwnerEnabled(Agent agent) {
        User owner = agent.getCreatedBy();
        return owner == null || owner.isEnabled();
    }
}
