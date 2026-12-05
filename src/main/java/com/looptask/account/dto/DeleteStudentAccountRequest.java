package com.looptask.account.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;

public record DeleteStudentAccountRequest(
        @NotBlank(message = "Current password is required to delete your account.")
        String currentPassword,

        @AssertTrue(message = "Please confirm that you understand this deletion is permanent.")
        boolean confirmDeletion
) {
    @Override
    public String toString() {
        return "DeleteStudentAccountRequest[currentPassword=[PROTECTED], confirmDeletion=" + confirmDeletion + "]";
    }
}
