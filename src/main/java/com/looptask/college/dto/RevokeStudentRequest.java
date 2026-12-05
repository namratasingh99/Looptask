package com.looptask.college.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Reason submitted by a College Admin when revoking a student's college association.
 */
public record RevokeStudentRequest(
        @NotBlank(message = "A revocation reason is required.")
        @Size(min = 3, max = 500, message = "Reason must be between 3 and 500 characters.")
        String reason
) {
}

