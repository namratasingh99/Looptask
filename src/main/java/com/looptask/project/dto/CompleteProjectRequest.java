package com.looptask.project.dto;

import jakarta.validation.constraints.Size;

/**
 * Creator request to approve the final deliverable and mark the project completed.
 */
public record CompleteProjectRequest(
        Long submissionId,

        @Size(max = 2000, message = "Feedback must not exceed 2000 characters.")
        String feedback
) {
}
