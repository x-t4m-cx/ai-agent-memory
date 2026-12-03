package com.agentmemory.user_project_service.agent;

import com.agentmemory.user_project_service.access.ApiKeySupport;
import com.agentmemory.user_project_service.agent.dto.AgentCreateRequest;
import com.agentmemory.user_project_service.agent.dto.AgentCreatedResponse;
import com.agentmemory.user_project_service.agent.dto.AgentResponse;
import com.agentmemory.user_project_service.common.exception.ApiConflictException;
import com.agentmemory.user_project_service.common.exception.ApiNotFoundException;
import com.agentmemory.user_project_service.entity.Agent;
import com.agentmemory.user_project_service.entity.AgentProject;
import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.repository.AgentProjectRepository;
import com.agentmemory.user_project_service.repository.AgentRepository;
import com.agentmemory.user_project_service.repository.ProjectMemberRepository;
import com.agentmemory.user_project_service.repository.ProjectRepository;
import com.agentmemory.user_project_service.repository.UserRepository;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Бизнес-логика управления ИИ-агентами и их привязками к проектам.
 *
 * <p>
 * Открытый API-ключ генерируется при создании агента и возвращается пользователю ровно один раз; в базе данных хранятся
 * только SHA-256-хэш и префикс ключа.
 */
@Service
public class AgentService {

    private final AgentRepository agentRepository;
    private final AgentProjectRepository agentProjectRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public AgentService(AgentRepository agentRepository, AgentProjectRepository agentProjectRepository,
            ProjectRepository projectRepository, ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository) {
        this.agentRepository = agentRepository;
        this.agentProjectRepository = agentProjectRepository;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
    }

    /**
     * Создаёт ИИ-агента и генерирует для него API-ключ.
     *
     * @param request
     *            параметры нового агента
     * @param user
     *            текущий пользователь (администратор или разработчик)
     * @return созданный агент и открытый API-ключ, который больше не будет показан
     */
    @Transactional
    public AgentCreatedResponse create(AgentCreateRequest request, AuthenticatedUser user) {
        requireDeveloperOrAdmin(user);
        User owner = requireUser(user.getId());
        String rawApiKey = ApiKeySupport.generateRawKey(secureRandom);
        Agent agent = new Agent(request.getName(), request.getDescription(), ApiKeySupport.sha256Hex(rawApiKey),
                ApiKeySupport.prefix(rawApiKey), owner);
        Agent saved = agentRepository.save(agent);
        return new AgentCreatedResponse(toResponse(saved), rawApiKey);
    }

    /**
     * Возвращает агентов, доступных пользователю: администратору — всех, разработчику — только созданных им.
     *
     * @param user
     *            текущий аутентифицированный пользователь
     * @return список агентов, отсортированный по имени
     */
    @Transactional(readOnly = true)
    public List<AgentResponse> listMine(AuthenticatedUser user) {
        List<Agent> agents;
        if (user.isAdmin()) {
            agents = agentRepository.findAllByOrderByCreatedAtDesc();
        } else if (user.isDeveloper()) {
            agents = agentRepository.findAllByCreatedBy_Id(user.getId());
        } else {
            throw new AccessDeniedException("Недостаточно прав для просмотра агентов");
        }
        return agents.stream().sorted(byName()).map(AgentService::toResponse).toList();
    }

    /**
     * Привязывает агента к проекту. Администратор может привязать любого агента, разработчик — только созданного им
     * самим и только к доступному проекту.
     *
     * @param projectId
     *            идентификатор проекта
     * @param agentId
     *            идентификатор агента
     * @param user
     *            текущий аутентифицированный пользователь
     * @return представление привязанного агента
     */
    @Transactional
    public AgentResponse attach(UUID projectId, UUID agentId, AuthenticatedUser user) {
        requireProjectAccess(projectId, user);
        Project project = requireProject(projectId);
        Agent agent = requireAgent(agentId);
        if (!user.isAdmin() && !isOwner(agent, user)) {
            throw new AccessDeniedException("Агент создан другим пользователем");
        }
        if (agentProjectRepository.existsByAgent_IdAndProject_Id(agentId, projectId)) {
            throw new ApiConflictException("Агент уже привязан к проекту");
        }
        agentProjectRepository.save(new AgentProject(agent, project));
        return toResponse(agent);
    }

    /**
     * Отвязывает агента от проекта. Администратор может отвязать любого агента, разработчик — только созданного им
     * самим и только от доступного проекта.
     *
     * @param projectId
     *            идентификатор проекта
     * @param agentId
     *            идентификатор агента
     * @param user
     *            текущий аутентифицированный пользователь
     */
    @Transactional
    public void detach(UUID projectId, UUID agentId, AuthenticatedUser user) {
        requireProjectAccess(projectId, user);
        requireProject(projectId);
        Agent agent = requireAgent(agentId);
        if (!user.isAdmin() && !isOwner(agent, user)) {
            throw new AccessDeniedException("Агент создан другим пользователем");
        }
        if (!agentProjectRepository.existsByAgent_IdAndProject_Id(agentId, projectId)) {
            throw ApiNotFoundException.of("Привязка агента к проекту", agentId);
        }
        agentProjectRepository.deleteByAgent_IdAndProject_Id(agentId, projectId);
    }

    /**
     * Возвращает агентов, привязанных к проекту.
     *
     * @param projectId
     *            идентификатор проекта
     * @param user
     *            текущий аутентифицированный пользователь
     * @return агенты проекта, отсортированные по имени
     */
    @Transactional(readOnly = true)
    public List<AgentResponse> listProjectAgents(UUID projectId, AuthenticatedUser user) {
        requireProjectAccess(projectId, user);
        requireProject(projectId);
        return agentProjectRepository.findAllByProject_Id(projectId).stream().map(AgentProject::getAgent)
                .sorted(byName()).map(AgentService::toResponse).toList();
    }

    private void requireDeveloperOrAdmin(AuthenticatedUser user) {
        if (!user.isAdmin() && !user.isDeveloper()) {
            throw new AccessDeniedException("Создавать агентов могут администраторы и разработчики");
        }
    }

    private void requireProjectAccess(UUID projectId, AuthenticatedUser user) {
        if (user.isAdmin()) {
            return;
        }
        if (!projectMemberRepository.existsByProject_IdAndUser_Id(projectId, user.getId())) {
            throw new AccessDeniedException("Нет доступа к проекту");
        }
    }

    private boolean isOwner(Agent agent, AuthenticatedUser user) {
        User owner = agent.getCreatedBy();
        return owner != null && user.getId().equals(owner.getId());
    }

    private Project requireProject(UUID projectId) {
        return projectRepository.findById(projectId).orElseThrow(() -> ApiNotFoundException.of("Проект", projectId));
    }

    private Agent requireAgent(UUID agentId) {
        return agentRepository.findById(agentId).orElseThrow(() -> ApiNotFoundException.of("Агент", agentId));
    }

    private User requireUser(UUID userId) {
        return userRepository.findById(userId).orElseThrow(() -> ApiNotFoundException.of("Пользователь", userId));
    }

    private static Comparator<Agent> byName() {
        return Comparator.comparing(Agent::getName, Comparator.nullsLast(String::compareToIgnoreCase));
    }

    private static AgentResponse toResponse(Agent agent) {
        User owner = agent.getCreatedBy();
        return new AgentResponse(agent.getId(), agent.getName(), agent.getDescription(), agent.getApiKeyPrefix(),
                agent.getApiKeyCreatedAt(), agent.getCreatedAt(), owner == null ? null : owner.getId());
    }
}
