package com.looptask.application;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<Application, Long> {

    Optional<Application> findByTaskIdAndApplicantUserId(Long taskId, Long applicantUserId);

    Page<Application> findByTaskIdOrderByCreatedAtDesc(Long taskId, Pageable pageable);

    List<Application> findByTaskIdAndStatusAndIdNot(Long taskId, ApplicationStatus status, Long excludedId);

    Page<Application> findByApplicantUserIdOrderByCreatedAtDesc(Long applicantUserId, Pageable pageable);

    Page<Application> findByApplicantUserIdAndStatusOrderByCreatedAtDesc(
            Long applicantUserId,
            ApplicationStatus status,
            Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Application a
            SET a.status = com.looptask.application.ApplicationStatus.REJECTED,
                a.decisionNote = :reason,
                a.decidedAt = :decidedAt,
                a.updatedAt = :decidedAt
            WHERE a.taskId = :taskId
              AND a.status = com.looptask.application.ApplicationStatus.PENDING
              AND a.id <> :acceptedApplicationId
            """)
    int rejectCompetingPendingApplications(
            @Param("taskId") Long taskId,
            @Param("acceptedApplicationId") Long acceptedApplicationId,
            @Param("reason") String reason,
            @Param("decidedAt") Instant decidedAt
    );

    long countByApplicantUserIdAndStatus(Long applicantUserId, ApplicationStatus status);
}
