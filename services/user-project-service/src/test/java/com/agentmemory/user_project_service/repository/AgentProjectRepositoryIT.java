package com.agentmemory.user_project_service.repository;

import com.agentmemory.user_project_service.entity.Agent;
import com.agentmemory.user_project_service.entity.AgentProject;
import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Интеграционные тесты {@link AgentProjectRepository} на реальном PostgreSQL.
 */
@Transactional
class AgentProjectRepositoryIT extends AbstractPostgresIntegrationTest {

    @Test
    void reportsAgentProjectLinkAndFindsLinks() {
        User owner = createUser("link-owner");
        Project project = createProject(owner, "link-project");
        Agent agent = createAgent(owner, "link-agent", "hash-link-agent");
        agentProjectRepository.saveAndFlush(new AgentProject(agent, project));

        assertThat(agentProjectRepository.existsByAgent_IdAndProject_Id(agent.getId(), project.getId())).isTrue();
        assertThat(agentProjectRepository.findAllByAgent_Id(agent.getId()))
                .extracting(link -> link.getProject().getId()).containsExactly(project.getId());
        assertThat(agentProjectRepository.findAllByProject_Id(project.getId()))
                .extracting(link -> link.getAgent().getId()).containsExactly(agent.getId());
    }

    @Test
    void deletesAgentProjectLink() {
        User owner = createUser("unlink-owner");
        Project project = createProject(owner, "unlink-project");
        Agent agent = createAgent(owner, "unlink-agent", "hash-unlink-agent");
        agentProjectRepository.saveAndFlush(new AgentProject(agent, project));

        agentProjectRepository.deleteByAgent_IdAndProject_Id(agent.getId(), project.getId());
        agentProjectRepository.flush();
        entityManager.clear();

        assertThat(agentProjectRepository.existsByAgent_IdAndProject_Id(agent.getId(), project.getId())).isFalse();
        assertThat(agentProjectRepository.findAllByAgent_Id(agent.getId())).isEmpty();
    }

    @Test
    void rejectsDuplicateAgentProjectLink() {
        User owner = createUser("duplicate-link-owner");
        Project project = createProject(owner, "duplicate-link-project");
        Agent agent = createAgent(owner, "duplicate-link-agent", "hash-duplicate-link-agent");
        agentProjectRepository.saveAndFlush(new AgentProject(agent, project));

        AgentProject duplicate = new AgentProject(agent, project);

        assertThatThrownBy(() -> agentProjectRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void cascadeDeletesLinksWhenAgentIsDeleted() {
        User owner = createUser("cascade-link-owner");
        Project project = createProject(owner, "cascade-link-project");
        Agent agent = createAgent(owner, "cascade-link-agent", "hash-cascade-link-agent");
        AgentProject link = new AgentProject(agent, project);
        agentProjectRepository.saveAndFlush(link);
        UUID agentId = agent.getId();
        entityManager.flush();

        // Удаляем агента в обход JPA: проверяется каскад ON DELETE CASCADE в БД.
        jdbcTemplate.update("delete from agents where id = ?", agentId);
        entityManager.clear();

        assertThat(agentProjectRepository.findAllByAgent_Id(agentId)).isEmpty();
        assertThat(agentProjectRepository.findAllByProject_Id(project.getId())).isEmpty();
    }
}
