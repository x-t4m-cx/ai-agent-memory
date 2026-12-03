package com.agentmemory.user_project_service.repository;

import com.agentmemory.user_project_service.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    @Query("""
            select project from Project project
            where project.id in (
                select member.project.id from ProjectMember member where member.user.id = :userId
            )
            order by project.createdAt desc
            """)
    List<Project> findAllByMemberId(@Param("userId") UUID userId);

    List<Project> findAllByOrderByCreatedAtDesc();
}
