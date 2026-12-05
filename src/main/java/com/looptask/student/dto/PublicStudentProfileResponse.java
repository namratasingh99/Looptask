package com.looptask.student.dto;

import com.looptask.skill.dto.StudentSkillResponse;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;

import java.util.List;

/**
 * Public-safe student profile view exposed when browsing students or reviewing applicants.
 * Never includes private email, account status, or internal verification notes.
 */
public record PublicStudentProfileResponse(
        Long userId,
        String fullName,
        Long collegeId,
        String collegeName,
        boolean collegeVerified,
        String profilePictureUrl,
        String bio,
        String course,
        String branch,
        Integer graduationYear,
        String educationDetails,
        String githubUrl,
        String linkedinUrl,
        String portfolioUrl,
        String projectsSummary,
        String achievements,
        int completionPercentage,
        double averageRating,
        long reviewCount,
        List<StudentSkillResponse> skills
) {
    public static PublicStudentProfileResponse from(
            StudentProfile profile,
            String collegeName,
            List<StudentSkillResponse> skills,
            double averageRating,
            long reviewCount
    ) {
        return new PublicStudentProfileResponse(
                profile.getUserId(),
                profile.getFullName(),
                profile.getUser().getCollegeId(),
                collegeName,
                profile.getCollegeVerificationStatus() == CollegeVerificationStatus.VERIFIED,
                profile.getProfilePictureUrl(),
                profile.getBio(),
                profile.getCourse(),
                profile.getBranch(),
                profile.getGraduationYear(),
                profile.getEducationDetails(),
                profile.getGithubUrl(),
                profile.getLinkedinUrl(),
                profile.getPortfolioUrl(),
                profile.getProjectsSummary(),
                profile.getAchievements(),
                profile.getCompletionPercentage(),
                averageRating,
                reviewCount,
                skills != null ? skills : List.of()
        );
    }
}
