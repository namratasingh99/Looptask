package com.looptask.project.dto;

import com.looptask.payment.PaymentStatus;
import com.looptask.project.Project;
import com.looptask.project.ProjectStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Participant view of an ongoing or completed project.
 */
public record ProjectResponse(
        Long id,
        Long taskId,
        Long applicationId,
        Long creatorUserId,
        String creatorName,
        Long freelancerUserId,
        String freelancerName,
        Long collegeId,
        String collegeName,
        String title,
        BigDecimal agreedAmount,
        ProjectStatus status,
        int progressPercentage,
        String progressNote,
        Instant deadline,
        Instant startedAt,
        Instant completedAt,
        Instant updatedAt,
        PaymentStatus paymentStatus,
        BigDecimal paidAmount,
        Long lastApprovedSubmissionId,
        String lastApprovedSubmissionTitle,
        Long progressApprovedByUserId,
        String progressApprovedByName,
        Instant progressApprovedAt
) {
    public ProjectResponse(
            Long id,
            Long taskId,
            Long applicationId,
            Long creatorUserId,
            String creatorName,
            Long freelancerUserId,
            String freelancerName,
            Long collegeId,
            String collegeName,
            String title,
            BigDecimal agreedAmount,
            ProjectStatus status,
            int progressPercentage,
            String progressNote,
            Instant deadline,
            Instant startedAt,
            Instant completedAt,
            Instant updatedAt
    ) {
        this(
                id, taskId, applicationId, creatorUserId, creatorName,
                freelancerUserId, freelancerName, collegeId, collegeName,
                title, agreedAmount, status, progressPercentage, progressNote,
                deadline, startedAt, completedAt, updatedAt,
                PaymentStatus.UNPAID, BigDecimal.ZERO,
                null, null, null, null, null
        );
    }

    public static ProjectResponse from(
            Project project,
            String creatorName,
            String freelancerName,
            String collegeName
    ) {
        return from(project, creatorName, freelancerName, collegeName,
                PaymentStatus.UNPAID, BigDecimal.ZERO, null, null);
    }

    public static ProjectResponse from(
            Project project,
            String creatorName,
            String freelancerName,
            String collegeName,
            PaymentStatus paymentStatus,
            BigDecimal paidAmount
    ) {
        return from(project, creatorName, freelancerName, collegeName,
                paymentStatus, paidAmount, null, null);
    }

    public static ProjectResponse from(
            Project project,
            String creatorName,
            String freelancerName,
            String collegeName,
            PaymentStatus paymentStatus,
            BigDecimal paidAmount,
            String lastApprovedSubmissionTitle,
            String progressApprovedByName
    ) {
        return new ProjectResponse(
                project.getId(),
                project.getTaskId(),
                project.getApplicationId(),
                project.getCreatorUserId(),
                creatorName,
                project.getFreelancerUserId(),
                freelancerName,
                project.getCollegeId(),
                collegeName,
                project.getTitle(),
                project.getAgreedAmount(),
                project.getStatus(),
                project.getProgressPercentage(),
                project.getProgressNote(),
                project.getDeadline(),
                project.getStartedAt(),
                project.getCompletedAt(),
                project.getUpdatedAt(),
                paymentStatus != null ? paymentStatus : PaymentStatus.UNPAID,
                paidAmount != null ? paidAmount : BigDecimal.ZERO,
                project.getLastApprovedSubmissionId(),
                lastApprovedSubmissionTitle,
                project.getProgressApprovedByUserId(),
                progressApprovedByName,
                project.getProgressApprovedAt()
        );
    }
}
