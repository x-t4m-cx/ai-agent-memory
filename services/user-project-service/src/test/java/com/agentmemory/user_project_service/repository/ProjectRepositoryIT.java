package com.agentmemory.user_project_service.repository;

import com.agentmemory.user_project_service.entity.Agent;
import com.agentmemory.user_project_service.entity.AgentProject;
import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.ProjectMember;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционные тесты {@link ProjectRepository} на реальном PostgreSQL.
 */
@Transactional
class ProjectRepositoryIT extends AbstractPostgresIntegrationTest {

    @Test
    void findsProjectsWhereUserIsMember() {
        User owner = createUser("project-owner");
        User member = createUser("project-member");
        Project firstProject = createProject(owner, "first-project");
        Project secondProject = createProject(owner, "second-project");
        createProject(owner, "foreign-project");
        projectMemberRepository.saveAndFlush(new ProjectMember(firstProject, member));
        projectMemberRepository.saveAndFlush(new ProjectMember(secondProject, member));

        assertThat(projectRepository.findAllByMemberId(member.getId())).extracting(Project::getId)
                .containsExactlyInAnyOrder(firstProject.getId(), secondProject.getId());
        assertThat(projectRepository.findAllByMemberId(owner.getId())).isEmpty();
    }

    @Test
    void sortsProjectsByCreatedAtDescending() {
        User owner = createUser("order-owner");
        Project older = createProject(owner, "older-project");
        Project newer = createProject(owner, "newer-project");
        jdbcTemplate.update("update projects set created_at = ? where id = ?",
                Timestamp.from(Instant.parse("2024-01-01T00:00:00Z")), older.getId());
        jdbcTemplate.update("update projects set created_at = ? where id = ?",
                Timestamp.from(Instant.parse("2025-01-01T00:00:00Z")), newer.getId());
        entityManager.clear();

        assertThat(projectRepository.findAllByOrderByCreatedAtDesc()).extracting(Project::getName)
                .containsExactly("newer-project", "older-project");
    }

    @Test
    void deletesProjectMembersAndAgentProjectsOnProjectDelete() {
        User owner = createUser("cascade-owner");
        User member = createUser("cascade-member");
        Project project = createProject(owner, "cascade-project");
        projectMemberRepository.saveAndFlush(new ProjectMember(project, member));
        Agent agent = createAgent(owner, "cascade-agent", "cascade-agent-api-key-hash");
        agentProjectRepository.saveAndFlush(new AgentProject(agent, project));
        UUID projectId = project.getId();
        entityManager.flush();

        // Удаляем проект в обход JPA: проверяется каскад ON DELETE CASCADE в БД.
        jdbcTemplate.update("delete from projects where id = ?", projectId);
        entityManager.clear();

        assertThat(projectMemberRepository.findAllByProject_Id(projectId)).isEmpty();
        assertThat(agentProjectRepository.findAllByProject_Id(projectId)).isEmpty();
    }
}
