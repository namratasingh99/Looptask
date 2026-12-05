package com.looptask.auth.dto;

import com.looptask.auth.validation.StrongPassword;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Payload submitted by an invited College Admin to set a password and activate their account.
 */
public record AcceptCollegeAdminInviteRequest(
        @NotBlank(message = "Invitation token is required.")
        @Size(max = 128, message = "Invalid invitation token.")
        String token,

        @StrongPassword
        String password
) {

    @Override
    public String toString() {
        return "AcceptCollegeAdminInviteRequest[token=[PROTECTED], password=[PROTECTED]]";
    }
}

