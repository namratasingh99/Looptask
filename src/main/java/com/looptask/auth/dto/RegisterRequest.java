package com.looptask.auth.dto;

import com.looptask.auth.validation.StrongPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Student registration payload. Requires selecting an active college ID and omits any role
 * or verification status fields so callers can never self-assign privileges.
 */
public record RegisterRequest(
        @NotBlank(message = "Full name is required.")
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters.")
        String fullName,

        @NotBlank(message = "Email address is required.")
        @Email(message = "Please enter a valid email address.")
        @Size(max = 255, message = "Email address must not exceed 255 characters.")
        String email,

        @StrongPassword
        String password,

        @NotNull(message = "Please select your college.")
        Long collegeId
) {

    @Override
    public String toString() {
        return "RegisterRequest[fullName=" + fullName
                + ", email=" + email
                + ", password=[PROTECTED]"
                + ", collegeId=" + collegeId + "]";
    }
}
