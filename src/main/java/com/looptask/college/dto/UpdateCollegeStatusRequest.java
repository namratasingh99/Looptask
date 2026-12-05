package com.looptask.college.dto;

import com.looptask.college.CollegeStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Payload for updating a college's approval or suspension status.
 */
public record UpdateCollegeStatusRequest(
        @NotNull(message = "Status is required.")
        CollegeStatus status
) {
}

