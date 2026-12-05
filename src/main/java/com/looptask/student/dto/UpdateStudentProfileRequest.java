package com.looptask.student.dto;

import com.looptask.common.validation.ValidHttpUrl;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Editable profile fields submitted by the authenticated student for their own profile.
 */
public record UpdateStudentProfileRequest(
        @NotBlank(message = "Full name is required.")
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters.")
        String fullName,

        @ValidHttpUrl
        @Size(max = 500, message = "Profile picture URL must not exceed 500 characters.")
        String profilePictureUrl,

        @Size(max = 1500, message = "Bio must not exceed 1500 characters.")
        String bio,

        @Size(max = 120, message = "Course must not exceed 120 characters.")
        String course,

        @Size(max = 120, message = "Branch must not exceed 120 characters.")
        String branch,

        @Min(value = 2000, message = "Graduation year must be 2000 or later.")
        @Max(value = 2040, message = "Graduation year must be 2040 or earlier.")
        Integer graduationYear,

        @Size(max = 500, message = "Education details must not exceed 500 characters.")
        String educationDetails,

        @ValidHttpUrl
        @Size(max = 500, message = "GitHub URL must not exceed 500 characters.")
        String githubUrl,

        @ValidHttpUrl
        @Size(max = 500, message = "LinkedIn URL must not exceed 500 characters.")
        String linkedinUrl,

        @ValidHttpUrl
        @Size(max = 500, message = "Portfolio URL must not exceed 500 characters.")
        String portfolioUrl,

        @Size(max = 4000, message = "Projects summary must not exceed 4000 characters.")
        String projectsSummary,

        @Size(max = 4000, message = "Achievements must not exceed 4000 characters.")
        String achievements,

        Boolean isPublic
) {
}
