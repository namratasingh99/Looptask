package com.looptask.college.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Payload used by Super Admin to invite a College Admin for an active college.
 */
public record InviteCollegeAdminRequest(
        @NotBlank(message = "Full name is required.")
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters.")
        String fullName,

        @NotBlank(message = "Email address is required.")
        @Email(message = "Please enter a valid email address.")
        @Size(max = 255, message = "Email address must not exceed 255 characters.")
        String email,

        @NotNull(message = "College ID is required.")
        Long collegeId
) {
}

