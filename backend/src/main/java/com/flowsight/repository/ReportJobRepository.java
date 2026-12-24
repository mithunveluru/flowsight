package com.flowsight.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import com.flowsight.entity.ReportJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReportJobRepository extends JpaRepository<ReportJob, UUID> {

    Page<ReportJob> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Optional<ReportJob> findByIdAndUserId(UUID id, UUID userId);

    @Transactional
    @Modifying
    @Query("""
        UPDATE ReportJob j SET j.status = com.flowsight.entity.ReportJobStatus.READY,
            j.pdfPath = :path, j.pdfSizeBytes = :size, j.completedAt = :now
        WHERE j.id = :id
        """)
    int markReady(@Param("id") UUID id, @Param("path") String path, @Param("size") Long size, @Param("now") Instant now);

    @Transactional
    @Modifying
    @Query("""
        UPDATE ReportJob j SET j.status = com.flowsight.entity.ReportJobStatus.FAILED,
            j.errorMessage = 'The report was interrupted. Try again.', j.completedAt = :now
        WHERE j.status IN (com.flowsight.entity.ReportJobStatus.PENDING, com.flowsight.entity.ReportJobStatus.GENERATING)
          AND j.createdAt < :cutoff
        """)
    int failStalled(@Param("cutoff") Instant cutoff, @Param("now") Instant now);

    @Query("SELECT e.pdfPath FROM ReportJob e WHERE e.user.id = :userId AND e.pdfPath IS NOT NULL")
    List<String> findFilesByUserId(@Param("userId") UUID userId);
}
