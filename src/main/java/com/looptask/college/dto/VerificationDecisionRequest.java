package com.looptask.college.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional note submitted when verifying or rejecting a student's college status.
 */
public record VerificationDecisionRequest(
        @Size(max = 500, message = "Note must not exceed 500 characters.")
        String note
) {
}

