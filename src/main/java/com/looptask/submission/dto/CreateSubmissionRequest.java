package com.looptask.submission.dto;

import com.looptask.common.validation.ValidHttpUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Freelancer deliverable and progress evidence submission for an active project.
 */
public record CreateSubmissionRequest(
        @NotBlank(message = "Work title is required.")
        @Size(min = 3, max = 160, message = "Work title must be between 3 and 160 characters.")
        String title,

        @NotBlank(message = "Detailed work description is required.")
        @Size(min = 10, max = 4000, message = "Work description must be between 10 and 4000 characters.")
        String summary,

        @Size(max = 4000, message = "Completed work notes must not exceed 4000 characters.")
        String completedWork,

        @Size(max = 4000, message = "Remaining work notes must not exceed 4000 characters.")
        String remainingWork,

        @ValidHttpUrl
        @Size(max = 500, message = "GitHub repository URL must not exceed 500 characters.")
        String deliverableUrl,

        @ValidHttpUrl
        @Size(max = 500, message = "Live demo URL must not exceed 500 characters.")
        String demoUrl,

        @ValidHttpUrl
        @Size(max = 500, message = "Attachment URL must not exceed 500 characters.")
        String attachmentUrl
) {
    public CreateSubmissionRequest(String summary, String deliverableUrl, String attachmentUrl) {
        this("Work Evidence Update", summary, null, null, deliverableUrl, null, attachmentUrl);
    }
}
