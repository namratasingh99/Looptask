package com.looptask.college.dto;

import jakarta.validation.constraints.Size;

/**
 * Payload used by Super Admin to configure or clear a college's approved email domain.
 */
public record UpdateCollegeDomainRequest(
        @Size(max = 120, message = "Email domain must not exceed 120 characters.")
        String emailDomain
) {
}

