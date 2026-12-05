package com.looptask.project.dto;

import com.looptask.project.ProjectProgressHistory;

import java.time.Instant;

/**
 * Read-only view of an official progress approval event performed by the task creator.
 */
public record ProjectProgressHistoryResponse(
        Long id,
        Long projectId,
        Long submissionId,
        String submissionTitle,
        Long approvedByUserId,
        String approvedByName,
        int previousPercentage,
        int newPercentage,
        String note,
        Instant approvedAt
) {
    public static ProjectProgressHistoryResponse from(
            ProjectProgressHistory entry,
            String submissionTitle,
            String approvedByName
    ) {
        return new ProjectProgressHistoryResponse(
                entry.getId(),
                entry.getProjectId(),
                entry.getSubmissionId(),
                submissionTitle,
                entry.getApprovedByUserId(),
                approvedByName,
                entry.getPreviousPercentage(),
                entry.getNewPercentage(),
                entry.getNote(),
                entry.getApprovedAt()
        );
    }
}
