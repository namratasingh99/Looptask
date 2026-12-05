package com.looptask.student;

import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.review.ReviewRepository;
import com.looptask.skill.SkillService;
import com.looptask.student.dto.PrivateStudentProfileResponse;
import com.looptask.student.dto.PublicStudentProfileResponse;
import com.looptask.student.dto.UpdateStudentProfileRequest;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Manages student profile creation, editing, completion scoring, and public visibility filtering.
 */
@Service
public class StudentProfileService {

    private final StudentProfileRepository studentProfileRepository;
    private final UserRepository userRepository;
    private final CollegeRepository collegeRepository;
    private final SkillService skillService;
    private final ReviewRepository reviewRepository;

    public StudentProfileService(
            StudentProfileRepository studentProfileRepository,
            UserRepository userRepository,
            CollegeRepository collegeRepository,
            SkillService skillService,
            ReviewRepository reviewRepository
    ) {
        this.studentProfileRepository = studentProfileRepository;
        this.userRepository = userRepository;
        this.collegeRepository = collegeRepository;
        this.skillService = skillService;
        this.reviewRepository = reviewRepository;
    }

    @Transactional(readOnly = true)
    public PrivateStudentProfileResponse getOwnProfile(Long studentUserId) {
        StudentProfile profile = studentProfileRepository.findWithUserByUserId(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        return PrivateStudentProfileResponse.from(
                profile,
                resolveCollegeName(profile),
                skillService.getStudentSkills(studentUserId)
        );
    }

    @Transactional
    public PrivateStudentProfileResponse saveOwnProfile(Long studentUserId, UpdateStudentProfileRequest request) {
        User user = userRepository.findById(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
        if (user.getRole() != Role.STUDENT) {
            throw new BusinessException("Only student accounts have student profiles.", HttpStatus.FORBIDDEN);
        }

        StudentProfile profile = studentProfileRepository.findWithUserByUserId(studentUserId)
                .orElseGet(() -> new StudentProfile(
                        user,
                        request.fullName().trim(),
                        resolveCollegeNameFromId(user.getCollegeId())
                ));

        boolean isPublic = request.isPublic() != null ? request.isPublic() : profile.isPublic();
        profile.updateProfileDetails(
                request.fullName().trim(),
                trimOrNull(request.profilePictureUrl()),
                trimOrNull(request.bio()),
                trimOrNull(request.course()),
                trimOrNull(request.branch()),
                request.graduationYear(),
                trimOrNull(request.educationDetails()),
                trimOrNull(request.githubUrl()),
                trimOrNull(request.linkedinUrl()),
                trimOrNull(request.portfolioUrl()),
                trimOrNull(request.projectsSummary()),
                trimOrNull(request.achievements()),
                isPublic
        );

        StudentProfile saved = studentProfileRepository.save(profile);
        return PrivateStudentProfileResponse.from(
                saved,
                resolveCollegeName(saved),
                skillService.getStudentSkills(studentUserId)
        );
    }

    @Transactional(readOnly = true)
    public PublicStudentProfileResponse getPublicProfile(Long targetUserId, Long viewerUserId) {
        StudentProfile profile = studentProfileRepository.findWithUserByUserId(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        boolean isOwner = targetUserId.equals(viewerUserId);
        if (!isOwner && (!profile.isPublic() || profile.getUser().getAccountStatus() != AccountStatus.ACTIVE)) {
            throw new ResourceNotFoundException("Student profile not found.");
        }
        long reviewCount = reviewRepository.countByRevieweeUserId(targetUserId);
        Double rawAvg = reviewRepository.findAverageRatingByRevieweeUserId(targetUserId);
        double averageRating = rawAvg != null ? Math.round(rawAvg * 100.0) / 100.0 : 0.0;
        return PublicStudentProfileResponse.from(
                profile,
                resolveCollegeName(profile),
                skillService.getStudentSkills(targetUserId),
                averageRating,
                reviewCount
        );
    }

    private String resolveCollegeName(StudentProfile profile) {
        Long collegeId = profile.getUser().getCollegeId();
        if (collegeId != null) {
            return collegeRepository.findById(collegeId)
                    .map(College::getName)
                    .orElse(profile.getRequestedCollegeName());
        }
        return profile.getRequestedCollegeName();
    }

    private String resolveCollegeNameFromId(Long collegeId) {
        if (collegeId == null) {
            return "Unassigned";
        }
        return collegeRepository.findById(collegeId)
                .map(College::getName)
                .orElse("Unassigned");
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
