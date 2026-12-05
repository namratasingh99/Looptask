package com.looptask.auth.dto;

import com.looptask.auth.validation.StrongPassword;
import jakarta.validation.constraints.NotBlank;

/**
 * Authenticated password change payload requiring current password confirmation.
 */
public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required.")
        String currentPassword,

        @StrongPassword
        String newPassword
) {
    @Override
    public String toString() {
        return "ChangePasswordRequest[currentPassword=[PROTECTED], newPassword=[PROTECTED]]";
    }
}
