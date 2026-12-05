package com.looptask.payment.dto;

import jakarta.validation.constraints.Size;

/**
 * Payee (freelancer) confirmation of received offline/UPI funds, or milestone payer ref note.
 */
public record ConfirmNoteRequest(
        @Size(max = 120, message = "Reference note must not exceed 120 characters.")
        String referenceNote,

        @Size(max = 500, message = "Note must not exceed 500 characters.")
        String note
) {
}
