package com.flowsight.repository;

import com.flowsight.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    Page<AuditLog> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    // the user's own entries, plus failed sign-ins and resets that only carry their email
    @Modifying
    @Query(value = "DELETE FROM audit_logs WHERE user_id = :userId OR metadata ->> 'email' = :email", nativeQuery = true)
    int deleteAllForUser(@Param("userId") UUID userId, @Param("email") String email);

    // V9 keeps rows whose user is gone (ON DELETE SET NULL); nobody needs them for more than a year
    @Modifying
    @Transactional
    @Query("DELETE FROM AuditLog a WHERE a.createdAt < :before")
    int deleteOlderThan(@Param("before") Instant before);
}
