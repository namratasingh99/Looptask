package com.looptask.college.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * 6-digit OTP submitted by a student to auto-verify an approved college email domain.
 */
public record VerifyCollegeOtpRequest(
        @NotBlank(message = "OTP code is required.")
        @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be a 6-digit numeric code.")
        String otp
) {
    @Override
    public String toString() {
        return "VerifyCollegeOtpRequest[otp=[PROTECTED]]";
    }
}

