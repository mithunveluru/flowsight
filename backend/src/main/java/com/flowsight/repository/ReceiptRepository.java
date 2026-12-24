package com.flowsight.repository;

import com.flowsight.entity.Receipt;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReceiptRepository extends JpaRepository<Receipt, UUID> {

    Page<Receipt> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Optional<Receipt> findByIdAndUserId(UUID id, UUID userId);

    // Row lock for confirm: a concurrent double-submit waits here, then sees the first transaction.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Receipt r WHERE r.id = :id AND r.user.id = :userId")
    Optional<Receipt> findByIdAndUserIdForUpdate(@Param("id") UUID id, @Param("userId") UUID userId);

    @Query("""
        SELECT r FROM Receipt r
        WHERE r.filePath IS NOT NULL AND r.imageDeletedAt IS NULL AND r.imageExpiresAt <= :now
        ORDER BY r.imageExpiresAt
        """)
    List<Receipt> findExpiredImages(@Param("now") Instant now, Pageable pageable);

    // conditional, so overlapping cleanup runs never claim the same row twice
    @Transactional
    @Modifying
    @Query("""
        UPDATE Receipt r SET r.filePath = NULL, r.imageDeletedAt = :now, r.updatedAt = :now
        WHERE r.id = :id AND r.filePath IS NOT NULL AND r.imageDeletedAt IS NULL AND r.imageExpiresAt <= :now
        """)
    int markImageDeleted(@Param("id") UUID id, @Param("now") Instant now);

    @Transactional
    @Modifying
    @Query("""
        UPDATE Receipt r SET r.status = com.flowsight.entity.ReceiptStatus.FAILED,
            r.errorMessage = 'Reading this receipt was interrupted. Enter the values or upload it again.', r.updatedAt = :now
        WHERE r.status IN (com.flowsight.entity.ReceiptStatus.PENDING, com.flowsight.entity.ReceiptStatus.PROCESSING)
          AND r.createdAt < :cutoff
        """)
    int failStalled(@Param("cutoff") Instant cutoff, @Param("now") Instant now);

    @Query("SELECT e.filePath FROM Receipt e WHERE e.user.id = :userId AND e.filePath IS NOT NULL")
    List<String> findFilesByUserId(@Param("userId") UUID userId);
}
