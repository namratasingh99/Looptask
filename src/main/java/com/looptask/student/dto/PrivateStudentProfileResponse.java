package com.looptask.student.dto;

import com.looptask.skill.dto.StudentSkillResponse;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.VerificationMethod;
import com.looptask.user.AccountStatus;
import com.looptask.user.User;

import java.time.Instant;
import java.util.List;

/**
 * Private profile view returned exclusively to the owning student.
 */
public record PrivateStudentProfileResponse(
        Long userId,
        String email,
        AccountStatus accountStatus,
        boolean emailVerified,
        Long collegeId,
        String collegeName,
        CollegeVerificationStatus collegeVerificationStatus,
        VerificationMethod verificationMethod,
        String verificationNote,
        String revocationReason,
        String fullName,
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
        boolean isPublic,
        int completionPercentage,
        List<StudentSkillResponse> skills,
        Instant updatedAt
) {
    public static PrivateStudentProfileResponse from(
            StudentProfile profile,
            String collegeName,
            List<StudentSkillResponse> skills
    ) {
        User user = profile.getUser();
        return new PrivateStudentProfileResponse(
                profile.getUserId(),
                user.getEmail(),
                user.getAccountStatus(),
                user.isEmailVerified(),
                user.getCollegeId(),
                collegeName,
                profile.getCollegeVerificationStatus(),
                profile.getVerificationMethod(),
                profile.getVerificationNote(),
                profile.getRevocationReason(),
                profile.getFullName(),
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
                profile.isPublic(),
                profile.getCompletionPercentage(),
                skills != null ? skills : List.of(),
                profile.getUpdatedAt()
        );
    }
}
