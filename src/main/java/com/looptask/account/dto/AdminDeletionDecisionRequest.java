package com.looptask.account.dto;

import jakarta.validation.constraints.Size;

public record AdminDeletionDecisionRequest(
        @Size(max = 500, message = "Note must not exceed 500 characters.")
        String note
) {
}
