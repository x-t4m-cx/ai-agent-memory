package com.agentmemory.user_project_service.project;

import com.agentmemory.user_project_service.common.exception.ApiBadRequestException;
import com.agentmemory.user_project_service.common.exception.ApiConflictException;
import com.agentmemory.user_project_service.common.exception.ApiNotFoundException;
import com.agentmemory.user_project_service.entity.AgentProject;
import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.ProjectMember;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.project.dto.MemberResponse;
import com.agentmemory.user_project_service.project.dto.ProjectRequest;
import com.agentmemory.user_project_service.project.dto.ProjectResponse;
import com.agentmemory.user_project_service.project.dto.UserSummary;
import com.agentmemory.user_project_service.repository.AgentProjectRepository;
import com.agentmemory.user_project_service.repository.ProjectMemberRepository;
import com.agentmemory.user_project_service.repository.ProjectRepository;
import com.agentmemory.user_project_service.repository.UserRepository;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Бизнес-логика управления проектами и их участниками.
 *
 * <p>
 * Проверки прав выполняются в сервисе: администратор видит и изменяет все проекты, разработчик — только проекты, в
 * которых он состоит участником.
 */
@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final AgentProjectRepository agentProjectRepository;
    private final UserRepository userRepository;

    public ProjectService(ProjectRepository projectRepository, ProjectMemberRepository projectMemberRepository,
            AgentProjectRepository agentProjectRepository, UserRepository userRepository) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.agentProjectRepository = agentProjectRepository;
        this.userRepository = userRepository;
    }

    /**
     * Возвращает проекты, доступные пользователю: администратору — все, разработчику — только проекты его участия.
     *
     * @param user
     *            текущий аутентифицированный пользователь
     * @return список проектов, отсортированный по дате создания (новые первыми)
     */
    @Transactional(readOnly = true)
    public List<ProjectResponse> listAccessible(AuthenticatedUser user) {
        if (user.isAdmin()) {
            return projectRepository.findAllByOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
        }
        if (!user.isDeveloper()) {
            throw new AccessDeniedException("Недостаточно прав для просмотра проектов");
        }
        return projectRepository.findAllByMemberId(user.getId()).stream().map(this::toResponse).toList();
    }

    /**
     * Возвращает проект, если он доступен пользователю.
     *
     * @param projectId
     *            идентификатор проекта
     * @param user
     *            текущий аутентифицированный пользователь
     * @return представление проекта
     */
    @Transactional(readOnly = true)
    public ProjectResponse get(UUID projectId, AuthenticatedUser user) {
        Project project = requireAccessibleProject(projectId, user);
        return toResponse(project);
    }

    /**
     * Создаёт проект. Доступно только администратору.
     *
     * @param request
     *            параметры нового проекта
     * @param admin
     *            текущий администратор
     * @return представление созданного проекта
     */
    @Transactional
    public ProjectResponse create(ProjectRequest request, AuthenticatedUser admin) {
        requireAdmin(admin);
        User creator = requireUser(admin.getId());
        Project project = new Project(request.getName(), request.getDescription(), creator);
        Project saved = projectRepository.save(project);
        return toResponse(saved);
    }

    /**
     * Обновляет название и описание проекта. Доступно только администратору.
     *
     * @param projectId
     *            идентификатор проекта
     * @param request
     *            новые параметры проекта
     * @param admin
     *            текущий администратор
     * @return представление обновлённого проекта
     */
    @Transactional
    public ProjectResponse update(UUID projectId, ProjectRequest request, AuthenticatedUser admin) {
        requireAdmin(admin);
        Project project = requireProject(projectId);
        project.rename(request.getName(), request.getDescription());
        Project saved = projectRepository.save(project);
        return toResponse(saved);
    }

    /**
     * Удаляет проект вместе с участниками и привязками агентов. Доступно только администратору.
     *
     * @param projectId
     *            идентификатор проекта
     * @param admin
     *            текущий администратор
     */
    @Transactional
    public void delete(UUID projectId, AuthenticatedUser admin) {
        requireAdmin(admin);
        Project project = requireProject(projectId);
        projectRepository.delete(project);
    }

    /**
     * Возвращает участников проекта.
     *
     * @param projectId
     *            идентификатор проекта
     * @param user
     *            текущий аутентифицированный пользователь
     * @return участники проекта, отсортированные по логину
     */
    @Transactional(readOnly = true)
    public List<MemberResponse> listMembers(UUID projectId, AuthenticatedUser user) {
        requireAccessibleProject(projectId, user);
        return projectMemberRepository
                .findAllByProject_Id(projectId).stream().map(this::toMemberResponse).sorted(Comparator
                        .comparing(MemberResponse::getLogin, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
    }

    /**
     * Добавляет пользователя с ролью DEVELOPER в проект. Доступно только администратору.
     *
     * @param projectId
     *            идентификатор проекта
     * @param userId
     *            идентификатор добавляемого пользователя
     * @param admin
     *            текущий администратор
     * @return представление добавленного участника
     */
    @Transactional
    public MemberResponse addMember(UUID projectId, UUID userId, AuthenticatedUser admin) {
        requireAdmin(admin);
        Project project = requireProject(projectId);
        User member = requireUser(userId);
        if (!member.hasRole(RoleName.DEVELOPER)) {
            throw new ApiBadRequestException("Пользователь не имеет роли DEVELOPER");
        }
        if (projectMemberRepository.existsByProject_IdAndUser_Id(projectId, userId)) {
            throw new ApiConflictException("Пользователь уже является участником проекта");
        }
        ProjectMember saved = projectMemberRepository.save(new ProjectMember(project, member));
        return toMemberResponse(saved);
    }

    /**
     * Удаляет участника из проекта и отвязывает от проекта всех агентов, созданных этим пользователем: после потери
     * участия его агенты не должны сохранять доступ к памяти проекта. Доступно только администратору.
     *
     * @param projectId
     *            идентификатор проекта
     * @param userId
     *            идентификатор удаляемого пользователя
     * @param admin
     *            текущий администратор
     */
    @Transactional
    public void removeMember(UUID projectId, UUID userId, AuthenticatedUser admin) {
        requireAdmin(admin);
        requireProject(projectId);
        if (!projectMemberRepository.existsByProject_IdAndUser_Id(projectId, userId)) {
            throw ApiNotFoundException.of("Участник проекта", userId);
        }
        projectMemberRepository.deleteByProject_IdAndUser_Id(projectId, userId);
        detachAgentsOwnedBy(projectId, userId);
    }

    private void detachAgentsOwnedBy(UUID projectId, UUID userId) {
        List<AgentProject> links = agentProjectRepository.findAllByProject_Id(projectId);
        for (AgentProject link : links) {
            User owner = link.getAgent().getCreatedBy();
            if (owner != null && owner.getId().equals(userId)) {
                agentProjectRepository.delete(link);
            }
        }
    }

    private void requireAdmin(AuthenticatedUser user) {
        if (!user.isAdmin()) {
            throw new AccessDeniedException("Действие доступно только администратору");
        }
    }

    private Project requireAccessibleProject(UUID projectId, AuthenticatedUser user) {
        if (!user.isAdmin() && !projectMemberRepository.existsByProject_IdAndUser_Id(projectId, user.getId())) {
            throw new AccessDeniedException("Нет доступа к проекту");
        }
        return requireProject(projectId);
    }

    private Project requireProject(UUID projectId) {
        return projectRepository.findById(projectId).orElseThrow(() -> ApiNotFoundException.of("Проект", projectId));
    }

    private User requireUser(UUID userId) {
        return userRepository.findById(userId).orElseThrow(() -> ApiNotFoundException.of("Пользователь", userId));
    }

    private ProjectResponse toResponse(Project project) {
        User createdBy = project.getCreatedBy();
        UserSummary summary = createdBy == null ? null : new UserSummary(createdBy.getId(), createdBy.getLogin());
        return new ProjectResponse(project.getId(), project.getName(), project.getDescription(), summary,
                project.getCreatedAt(), project.getMembers().size(), project.getAgents().size());
    }

    private MemberResponse toMemberResponse(ProjectMember member) {
        User user = member.getUser();
        return new MemberResponse(user.getId(), user.getLogin(), user.getFullName(), member.getCreatedAt());
    }
}
