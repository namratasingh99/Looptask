package com.looptask.payment.dto;

import com.looptask.payment.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Payer (task creator) confirmation of an offline/UPI payment transfer.
 */
public record ConfirmPaymentRequest(
        @NotNull(message = "Paid amount is required.")
        @DecimalMin(value = "0.01", message = "Paid amount must be greater than zero.")
        BigDecimal paidAmount,

        @NotNull(message = "Payment method is required.")
        PaymentMethod paymentMethod,

        @Size(max = 120, message = "Reference note must not exceed 120 characters.")
        String referenceNote,

        @Size(max = 500, message = "Note must not exceed 500 characters.")
        String note
) {
}
