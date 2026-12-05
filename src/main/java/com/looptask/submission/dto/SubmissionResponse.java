package com.looptask.submission.dto;

import com.looptask.submission.Submission;
import com.looptask.submission.SubmissionStatus;

import java.time.Instant;
import java.util.List;

/**
 * Versioned work submission details returned to project participants.
 */
public record SubmissionResponse(
        Long id,
        Long projectId,
        Long submittedByUserId,
        String submittedByName,
        int versionNumber,
        String title,
        String summary,
        String completedWork,
        String remainingWork,
        String deliverableUrl,
        String demoUrl,
        String attachmentUrl,
        Integer approvedProgressPercentage,
        SubmissionStatus status,
        String reviewFeedback,
        Long reviewedByUserId,
        Instant reviewedAt,
        Instant createdAt,
        List<SubmissionFileResponse> files
) {
    public SubmissionResponse(
            Long id,
            Long projectId,
            Long submittedByUserId,
            String submittedByName,
            int versionNumber,
            String summary,
            String deliverableUrl,
            String attachmentUrl,
            SubmissionStatus status,
            String reviewFeedback,
            Long reviewedByUserId,
            Instant reviewedAt,
            Instant createdAt
    ) {
        this(
                id, projectId, submittedByUserId, submittedByName, versionNumber,
                "Work Update v" + versionNumber, summary, null, null,
                deliverableUrl, null, attachmentUrl, null,
                status, reviewFeedback, reviewedByUserId, reviewedAt, createdAt, List.of()
        );
    }

    public static SubmissionResponse from(Submission submission, String submittedByName) {
        return from(submission, submittedByName, List.of());
    }

    public static SubmissionResponse from(
            Submission submission,
            String submittedByName,
            List<SubmissionFileResponse> files
    ) {
        return new SubmissionResponse(
                submission.getId(),
                submission.getProjectId(),
                submission.getSubmittedByUserId(),
                submittedByName,
                submission.getVersionNumber(),
                submission.getTitle(),
                submission.getSummary(),
                submission.getCompletedWork(),
                submission.getRemainingWork(),
                submission.getDeliverableUrl(),
                submission.getDemoUrl(),
                submission.getAttachmentUrl(),
                submission.getApprovedProgressPercentage(),
                submission.getStatus(),
                submission.getReviewFeedback(),
                submission.getReviewedByUserId(),
                submission.getReviewedAt(),
                submission.getCreatedAt(),
                files != null ? files : List.of()
        );
    }
}
