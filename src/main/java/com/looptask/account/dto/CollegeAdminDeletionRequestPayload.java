package com.looptask.account.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CollegeAdminDeletionRequestPayload(
        @NotBlank(message = "Current password is required.")
        String currentPassword,

        @AssertTrue(message = "Please confirm that you understand your access will be suspended immediately.")
        boolean confirmRequest,

        @Size(max = 500, message = "Reason must not exceed 500 characters.")
        String reason
) {
    @Override
    public String toString() {
        return "CollegeAdminDeletionRequestPayload[currentPassword=[PROTECTED], confirmRequest=" + confirmRequest + "]";
    }
}
