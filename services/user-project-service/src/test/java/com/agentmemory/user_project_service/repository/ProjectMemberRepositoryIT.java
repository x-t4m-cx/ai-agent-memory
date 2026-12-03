package com.agentmemory.user_project_service.repository;

import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.ProjectMember;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Интеграционные тесты {@link ProjectMemberRepository} на реальном PostgreSQL.
 */
@Transactional
class ProjectMemberRepositoryIT extends AbstractPostgresIntegrationTest {

    @Test
    void reportsExistingMembershipAndCountsMembers() {
        User owner = createUser("member-owner");
        User firstMember = createUser("first-member");
        User secondMember = createUser("second-member");
        Project project = createProject(owner, "membership-project");
        projectMemberRepository.saveAndFlush(new ProjectMember(project, firstMember));
        projectMemberRepository.saveAndFlush(new ProjectMember(project, secondMember));

        assertThat(projectMemberRepository.existsByProject_IdAndUser_Id(project.getId(), firstMember.getId())).isTrue();
        assertThat(projectMemberRepository.existsByProject_IdAndUser_Id(project.getId(), owner.getId())).isFalse();
        assertThat(projectMemberRepository.countByProject_Id(project.getId())).isEqualTo(2);
    }

    @Test
    void findsMembershipsByProjectAndByUser() {
        User owner = createUser("lookup-owner");
        User member = createUser("lookup-member");
        Project firstProject = createProject(owner, "lookup-project-one");
        Project secondProject = createProject(owner, "lookup-project-two");
        projectMemberRepository.saveAndFlush(new ProjectMember(firstProject, member));
        projectMemberRepository.saveAndFlush(new ProjectMember(secondProject, member));

        assertThat(projectMemberRepository.findAllByProject_Id(firstProject.getId()))
                .extracting(membership -> membership.getUser().getId()).containsExactly(member.getId());
        assertThat(projectMemberRepository.findAllByUser_Id(member.getId()))
                .extracting(membership -> membership.getProject().getId())
                .containsExactlyInAnyOrder(firstProject.getId(), secondProject.getId());
    }

    @Test
    void deletesSingleMembership() {
        User owner = createUser("delete-owner");
        User member = createUser("delete-member");
        Project project = createProject(owner, "delete-project");
        projectMemberRepository.saveAndFlush(new ProjectMember(project, member));

        projectMemberRepository.deleteByProject_IdAndUser_Id(project.getId(), member.getId());
        projectMemberRepository.flush();
        entityManager.clear();

        assertThat(projectMemberRepository.existsByProject_IdAndUser_Id(project.getId(), member.getId())).isFalse();
        assertThat(projectMemberRepository.countByProject_Id(project.getId())).isZero();
    }

    @Test
    void rejectsDuplicateMembershipOnDatabaseLevel() {
        User owner = createUser("duplicate-owner");
        User member = createUser("duplicate-member");
        Project project = createProject(owner, "duplicate-project");
        projectMemberRepository.saveAndFlush(new ProjectMember(project, member));

        ProjectMember duplicate = new ProjectMember(project, member);

        assertThatThrownBy(() -> projectMemberRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void cascadeDeletesMembershipsWhenUserIsDeleted() {
        User owner = createUser("cascade-member-owner");
        User member = createUser("cascade-member");
        Project project = createProject(owner, "cascade-membership-project");
        projectMemberRepository.saveAndFlush(new ProjectMember(project, member));
        UUID memberId = member.getId();
        entityManager.flush();

        // Удаляем пользователя в обход JPA: проверяется каскад ON DELETE CASCADE в БД.
        jdbcTemplate.update("delete from users where id = ?", memberId);
        entityManager.clear();

        assertThat(projectMemberRepository.findAllByUser_Id(memberId)).isEmpty();
        assertThat(projectMemberRepository.countByProject_Id(project.getId())).isZero();
    }
}
