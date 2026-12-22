package com.flowsight.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import com.flowsight.entity.ReportJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReportJobRepository extends JpaRepository<ReportJob, UUID> {

    Page<ReportJob> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    Optional<ReportJob> findByIdAndUserId(UUID id, UUID userId);

    @Query("SELECT e.pdfPath FROM ReportJob e WHERE e.user.id = :userId AND e.pdfPath IS NOT NULL")
    List<String> findFilesByUserId(@Param("userId") UUID userId);
}
