package com.looptask.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request by the task creator to cancel an active project with a documented reason.
 */
public record CancelProjectRequest(
        @NotBlank(message = "Cancellation reason is required.")
        @Size(min = 5, max = 500, message = "Cancellation reason must be between 5 and 500 characters.")
        String reason
) {
}
