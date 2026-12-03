package com.agentmemory.user_project_service.repository;

import com.agentmemory.user_project_service.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

    Optional<UserSession> findByTokenHash(String tokenHash);

    List<UserSession> findAllByUser_Id(UUID userId);

    @Modifying
    @Query("""
            delete from UserSession session
            where session.expiresAt <= :now
               or session.revokedAt is not null
               or session.lastUsedAt <= :idleThreshold
            """)
    int deleteExpiredOrIdle(@Param("now") Instant now, @Param("idleThreshold") Instant idleThreshold);

    @Modifying
    @Query("delete from UserSession session where session.user.id = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
