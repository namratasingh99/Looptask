package com.looptask.college.dto;

import com.looptask.college.CollegeStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Payload used by Super Admin to register a new college.
 */
public record CreateCollegeRequest(
        @NotBlank(message = "College name is required.")
        @Size(min = 3, max = 180, message = "College name must be between 3 and 180 characters.")
        String name,

        @NotBlank(message = "College code is required.")
        @Pattern(regexp = "^[A-Za-z0-9_-]{2,32}$", message = "Code must be 2-32 alphanumeric, dash, or underscore characters.")
        String code,

        @Size(max = 120, message = "Email domain must not exceed 120 characters.")
        String emailDomain,

        @NotBlank(message = "City is required.")
        @Size(max = 100, message = "City must not exceed 100 characters.")
        String city,

        @NotBlank(message = "State is required.")
        @Size(max = 100, message = "State must not exceed 100 characters.")
        String state,

        CollegeStatus status
) {
}

