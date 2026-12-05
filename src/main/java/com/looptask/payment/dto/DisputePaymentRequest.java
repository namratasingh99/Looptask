package com.looptask.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request by either project participant to flag a payment discrepancy for audit review.
 */
public record DisputePaymentRequest(
        @NotBlank(message = "Dispute reason is required.")
        @Size(min = 5, max = 500, message = "Reason must be between 5 and 500 characters.")
        String reason
) {
}
