package com.looptask.submission.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Creator decision payload approving a work submission and setting the official progress percentage.
 */
public record ApproveSubmissionRequest(
        @NotNull(message = "Approved completion percentage is required.")
        @Min(value = 0, message = "Approved completion percentage must be between 0 and 100.")
        @Max(value = 100, message = "Approved completion percentage must be between 0 and 100.")
        Integer progressPercentage,

        @Size(max = 2000, message = "Feedback must not exceed 2000 characters.")
        String feedback
) {
}
