package com.agentmemory.user_project_service.repository;

import com.agentmemory.user_project_service.entity.Agent;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Интеграционные тесты {@link AgentRepository} на реальном PostgreSQL.
 */
@Transactional
class AgentRepositoryIT extends AbstractPostgresIntegrationTest {

    @Test
    void savesAgentAndFindsItByApiKeyHash() {
        User owner = createUser("agent-owner");
        Agent agent = createAgent(owner, "search-agent", "agent-api-key-hash-one");

        entityManager.flush();
        entityManager.clear();

        Agent found = agentRepository.findByApiKeyHash("agent-api-key-hash-one").orElseThrow();

        assertThat(found.getId()).isEqualTo(agent.getId());
        assertThat(found.getCreatedBy().getId()).isEqualTo(owner.getId());
        assertThat(found.isApiKeyActive()).isTrue();
        assertThat(found.getApiKeyPrefix()).isNotBlank();
        assertThat(agentRepository.findByApiKeyHash("unknown-hash")).isEmpty();
        assertThat(agentRepository.existsByApiKeyHash("agent-api-key-hash-one")).isTrue();
    }

    @Test
    void findsAgentsByOwner() {
        User firstOwner = createUser("first-agent-owner");
        User secondOwner = createUser("second-agent-owner");
        createAgent(firstOwner, "first-owner-agent", "hash-first-owner");
        createAgent(firstOwner, "first-owner-agent-two", "hash-first-owner-two");
        createAgent(secondOwner, "second-owner-agent", "hash-second-owner");

        assertThat(agentRepository.findAllByCreatedBy_Id(firstOwner.getId())).extracting(Agent::getName)
                .containsExactlyInAnyOrder("first-owner-agent", "first-owner-agent-two");
        assertThat(agentRepository.findAllByCreatedBy_Id(secondOwner.getId())).extracting(Agent::getName)
                .containsExactly("second-owner-agent");
    }

    @Test
    void allowsAgentWithoutOwner() {
        User owner = createUser("ownerless-agent-owner");
        Agent orphanAgent = new Agent("orphan-agent", "Агент без владельца", "hash-orphan", "key-prefix", null);
        agentRepository.saveAndFlush(orphanAgent);

        assertThat(agentRepository.findAllByCreatedBy_Id(owner.getId())).isEmpty();
        assertThat(agentRepository.findAllByOrderByCreatedAtDesc()).extracting(Agent::getName).contains("orphan-agent");
    }

    @Test
    void sortsAgentsByCreatedAtDescending() {
        User owner = createUser("agent-order-owner");
        Agent older = createAgent(owner, "older-agent", "hash-older-agent");
        Agent newer = createAgent(owner, "newer-agent", "hash-newer-agent");
        jdbcTemplate.update("update agents set created_at = ? where id = ?",
                Timestamp.from(Instant.parse("2024-01-01T00:00:00Z")), older.getId());
        jdbcTemplate.update("update agents set created_at = ? where id = ?",
                Timestamp.from(Instant.parse("2025-01-01T00:00:00Z")), newer.getId());
        entityManager.clear();

        assertThat(agentRepository.findAllByOrderByCreatedAtDesc()).extracting(Agent::getName)
                .containsExactly("newer-agent", "older-agent");
    }

    @Test
    void rejectsDuplicateApiKeyHash() {
        User owner = createUser("duplicate-agent-owner");
        createAgent(owner, "duplicate-agent", "hash-duplicate-agent");

        Agent duplicate = new Agent("duplicate-agent-two", "Дубликат хэша", "hash-duplicate-agent", "key-prefix",
                owner);

        assertThatThrownBy(() -> agentRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
