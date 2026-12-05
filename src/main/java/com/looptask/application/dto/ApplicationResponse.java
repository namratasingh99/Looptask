package com.looptask.application.dto;

import com.looptask.application.Application;
import com.looptask.application.ApplicationStatus;
import com.looptask.task.TaskStatus;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Public-safe representation of a task application for both applicants and task creators.
 */
public record ApplicationResponse(
        Long id,
        Long taskId,
        String taskTitle,
        TaskStatus taskStatus,
        Long applicantUserId,
        String applicantName,
        String applicantCollegeName,
        BigDecimal proposedAmount,
        Integer estimatedDays,
        String coverLetter,
        String portfolioNote,
        ApplicationStatus status,
        String decisionNote,
        Instant decidedAt,
        Instant createdAt
) {
    public static ApplicationResponse from(
            Application application,
            String taskTitle,
            TaskStatus taskStatus,
            String applicantName,
            String applicantCollegeName
    ) {
        return new ApplicationResponse(
                application.getId(),
                application.getTaskId(),
                taskTitle,
                taskStatus,
                application.getApplicantUserId(),
                applicantName,
                applicantCollegeName,
                application.getProposedAmount(),
                application.getEstimatedDays(),
                application.getCoverLetter(),
                application.getPortfolioNote(),
                application.getStatus(),
                application.getDecisionNote(),
                application.getDecidedAt(),
                application.getCreatedAt()
        );
    }
}
