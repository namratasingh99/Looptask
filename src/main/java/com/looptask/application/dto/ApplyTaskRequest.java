package com.looptask.application.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Proposal submitted by a verified student when applying to an OPEN task.
 */
public record ApplyTaskRequest(
        @NotNull(message = "Proposed amount is required.")
        @DecimalMin(value = "0.00", message = "Proposed amount cannot be negative.")
        BigDecimal proposedAmount,

        @Min(value = 1, message = "Estimated duration must be at least 1 day.")
        @Max(value = 365, message = "Estimated duration cannot exceed 365 days.")
        Integer estimatedDays,

        @NotBlank(message = "Cover letter / proposal is required.")
        @Size(min = 15, max = 3000, message = "Proposal must be between 15 and 3000 characters.")
        String coverLetter,

        @Size(max = 500, message = "Portfolio note must not exceed 500 characters.")
        String portfolioNote
) {
}
