package com.looptask.project.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Request by the assigned student freelancer to update project progress percentage and note.
 */
public record UpdateProjectProgressRequest(
        @Min(value = 0, message = "Progress percentage must be at least 0.")
        @Max(value = 100, message = "Progress percentage cannot exceed 100.")
        int progressPercentage,

        @Size(max = 500, message = "Progress note must not exceed 500 characters.")
        String progressNote
) {
}
