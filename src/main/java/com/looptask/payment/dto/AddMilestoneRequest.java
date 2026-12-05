package com.looptask.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Request to add a tracked payment milestone under a project payment record.
 */
public record AddMilestoneRequest(
        @NotBlank(message = "Milestone title is required.")
        @Size(min = 2, max = 140, message = "Milestone title must be between 2 and 140 characters.")
        String title,

        @NotNull(message = "Milestone amount is required.")
        @DecimalMin(value = "0.01", message = "Milestone amount must be positive.")
        BigDecimal amount
) {
}
