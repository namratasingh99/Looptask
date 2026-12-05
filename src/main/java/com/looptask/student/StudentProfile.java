package com.looptask.student;

import com.looptask.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.springframework.util.StringUtils;

import java.time.Instant;

/**
 * Student profile metadata, portfolio details, visibility preference, and college verification state.
 */
@Entity
@Table(name = "student_profiles")
public class StudentProfile {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "profile_picture_url", length = 500)
    private String profilePictureUrl;

    @Column(name = "bio", length = 1500)
    private String bio;

    @Column(name = "course", length = 120)
    private String course;

    @Column(name = "branch", length = 120)
    private String branch;

    @Column(name = "graduation_year")
    private Integer graduationYear;

    @Column(name = "education_details", length = 500)
    private String educationDetails;

    @Column(name = "github_url", length = 500)
    private String githubUrl;

    @Column(name = "linkedin_url", length = 500)
    private String linkedinUrl;

    @Column(name = "portfolio_url", length = 500)
    private String portfolioUrl;

    @Column(name = "projects_summary", columnDefinition = "TEXT")
    private String projectsSummary;

    @Column(name = "achievements", columnDefinition = "TEXT")
    private String achievements;

    @Column(name = "is_public", nullable = false)
    private boolean isPublic = true;

    @Column(name = "completion_percentage", nullable = false)
    private int completionPercentage = 10;

    @Column(name = "requested_college_name", nullable = false, length = 180)
    private String requestedCollegeName;

    @Enumerated(EnumType.STRING)
    @Column(name = "college_verification_status", nullable = false, length = 20)
    private CollegeVerificationStatus collegeVerificationStatus = CollegeVerificationStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_method", length = 20)
    private VerificationMethod verificationMethod;

    @Column(name = "verified_by")
    private Long verifiedBy;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "verification_note", length = 500)
    private String verificationNote;

    @Column(name = "manual_fallback_requested", nullable = false)
    private boolean manualFallbackRequested = false;

    @Column(name = "revoked_from_college_id")
    private Long revokedFromCollegeId;

    @Column(name = "revoked_by")
    private Long revokedBy;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revocation_reason", length = 500)
    private String revocationReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StudentProfile() {
    }

    public StudentProfile(User user, String fullName, String requestedCollegeName) {
        this.user = user;
        this.fullName = fullName;
        this.requestedCollegeName = requestedCollegeName;
        this.collegeVerificationStatus = CollegeVerificationStatus.PENDING;
        this.manualFallbackRequested = false;
        this.isPublic = true;
        this.completionPercentage = calculateCompletionPercentage();
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
        this.completionPercentage = calculateCompletionPercentage();
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
        this.completionPercentage = calculateCompletionPercentage();
    }

    public Long getUserId() {
        return userId;
    }

    public User getUser() {
        return user;
    }

    public String getFullName() {
        return fullName;
    }

    public String getProfilePictureUrl() {
        return profilePictureUrl;
    }

    public String getBio() {
        return bio;
    }

    public String getCourse() {
        return course;
    }

    public String getBranch() {
        return branch;
    }

    public Integer getGraduationYear() {
        return graduationYear;
    }

    public String getEducationDetails() {
        return educationDetails;
    }

    public String getGithubUrl() {
        return githubUrl;
    }

    public String getLinkedinUrl() {
        return linkedinUrl;
    }

    public String getPortfolioUrl() {
        return portfolioUrl;
    }

    public String getProjectsSummary() {
        return projectsSummary;
    }

    public String getAchievements() {
        return achievements;
    }

    public boolean isPublic() {
        return isPublic;
    }

    public int getCompletionPercentage() {
        return completionPercentage;
    }

    public String getRequestedCollegeName() {
        return requestedCollegeName;
    }

    public CollegeVerificationStatus getCollegeVerificationStatus() {
        return collegeVerificationStatus;
    }

    public VerificationMethod getVerificationMethod() {
        return verificationMethod;
    }

    public Long getVerifiedBy() {
        return verifiedBy;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public String getVerificationNote() {
        return verificationNote;
    }

    public boolean isManualFallbackRequested() {
        return manualFallbackRequested;
    }

    public Long getRevokedFromCollegeId() {
        return revokedFromCollegeId;
    }

    public Long getRevokedBy() {
        return revokedBy;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public String getRevocationReason() {
        return revocationReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updateProfileDetails(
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
            boolean isPublic
    ) {
        this.fullName = fullName;
        this.profilePictureUrl = profilePictureUrl;
        this.bio = bio;
        this.course = course;
        this.branch = branch;
        this.graduationYear = graduationYear;
        this.educationDetails = educationDetails;
        this.githubUrl = githubUrl;
        this.linkedinUrl = linkedinUrl;
        this.portfolioUrl = portfolioUrl;
        this.projectsSummary = projectsSummary;
        this.achievements = achievements;
        this.isPublic = isPublic;
        this.completionPercentage = calculateCompletionPercentage();
    }

    public int calculateCompletionPercentage() {
        int score = 0;
        if (StringUtils.hasText(fullName)) score += 10;
        if (StringUtils.hasText(bio)) score += 10;
        if (StringUtils.hasText(course)) score += 10;
        if (StringUtils.hasText(branch)) score += 10;
        if (graduationYear != null) score += 10;
        if (StringUtils.hasText(educationDetails)) score += 10;
        if (StringUtils.hasText(profilePictureUrl)) score += 10;
        if (StringUtils.hasText(githubUrl) || StringUtils.hasText(linkedinUrl) || StringUtils.hasText(portfolioUrl)) {
            score += 10;
        }
        if (StringUtils.hasText(projectsSummary)) score += 10;
        if (StringUtils.hasText(achievements)) score += 10;
        return score;
    }

    public void markAutoVerifiedByOtp(Instant now) {
        this.collegeVerificationStatus = CollegeVerificationStatus.VERIFIED;
        this.verificationMethod = VerificationMethod.EMAIL_OTP;
        this.verifiedBy = null;
        this.verifiedAt = now;
        this.verificationNote = "Verified via approved college email OTP.";
        this.manualFallbackRequested = false;
    }

    public void updateCollegeVerification(
            CollegeVerificationStatus status,
            Long verifierUserId,
            String note,
            Instant now
    ) {
        this.collegeVerificationStatus = status;
        this.verificationMethod = status == CollegeVerificationStatus.VERIFIED
                ? VerificationMethod.MANUAL_ADMIN
                : null;
        this.verifiedBy = verifierUserId;
        this.verifiedAt = now;
        this.verificationNote = note;
        this.manualFallbackRequested = false;
    }

    public void markManualFallbackRequested() {
        this.manualFallbackRequested = true;
        this.collegeVerificationStatus = CollegeVerificationStatus.PENDING;
        this.verificationMethod = null;
    }

    public void revokeCollegeVerification(Long collegeId, Long adminUserId, String reason, Instant now) {
        this.collegeVerificationStatus = CollegeVerificationStatus.REVOKED;
        this.verificationMethod = null;
        this.manualFallbackRequested = false;
        this.revokedFromCollegeId = collegeId;
        this.revokedBy = adminUserId;
        this.revokedAt = now;
        this.revocationReason = reason;
    }

    public void updateRequestedCollegeName(String collegeName) {
        this.requestedCollegeName = collegeName;
        this.collegeVerificationStatus = CollegeVerificationStatus.PENDING;
        this.verificationMethod = null;
        this.verifiedBy = null;
        this.verifiedAt = null;
        this.verificationNote = null;
        this.manualFallbackRequested = false;
    }

    /**
     * Anonymizes student PII while preserving FK integrity for shared tasks, projects,
     * submissions, payments, reviews, conversations, and audit history.
     */
    public void anonymizeForAccountDeletion(Long userId) {
        this.fullName = "Deleted Student #" + userId;
        this.profilePictureUrl = null;
        this.bio = null;
        this.course = null;
        this.branch = null;
        this.graduationYear = null;
        this.educationDetails = null;
        this.githubUrl = null;
        this.linkedinUrl = null;
        this.portfolioUrl = null;
        this.projectsSummary = null;
        this.achievements = null;
        this.verificationNote = null;
        this.revocationReason = null;
        this.isPublic = false;
        this.completionPercentage = 0;
    }
}
