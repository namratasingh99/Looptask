package com.looptask.student;

import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Shared guard ensuring marketplace write actions are performed only by active,
 * college-verified students with an assigned college.
 */
@Component
public class CollegeVerificationGuard {

    private final StudentProfileRepository studentProfileRepository;

    public CollegeVerificationGuard(StudentProfileRepository studentProfileRepository) {
        this.studentProfileRepository = studentProfileRepository;
    }

    public StudentProfile requireVerifiedStudent(Long userId) {
        StudentProfile profile = studentProfileRepository.findWithUserByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        User user = profile.getUser();
        if (user.getRole() != Role.STUDENT) {
            throw new BusinessException("Only student accounts can perform this action.", HttpStatus.FORBIDDEN);
        }
        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException("Your account must be active to perform this action.",
                    HttpStatus.FORBIDDEN);
        }
        if (user.getCollegeId() == null
                || profile.getCollegeVerificationStatus() != CollegeVerificationStatus.VERIFIED) {
            throw new BusinessException(
                    "College verification is required before posting tasks, applying, or collaborating.",
                    HttpStatus.FORBIDDEN
            );
        }
        return profile;
    }
}
