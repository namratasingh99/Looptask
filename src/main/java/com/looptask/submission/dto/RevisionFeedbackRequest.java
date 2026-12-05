package com.looptask.submission.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Feedback provided by the task creator when requesting revisions on submitted work.
 */
public record RevisionFeedbackRequest(
        @NotBlank(message = "Revision feedback is required.")
        @Size(min = 5, max = 2000, message = "Feedback must be between 5 and 2000 characters.")
        String feedback
) {
}
