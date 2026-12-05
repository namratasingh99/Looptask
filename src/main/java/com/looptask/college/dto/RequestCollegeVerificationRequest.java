package com.looptask.college.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Used by a rejected or revoked student to request verification with an active college.
 */
public record RequestCollegeVerificationRequest(
        @NotNull(message = "Please select a college.")
        Long collegeId
) {
}

