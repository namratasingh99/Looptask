package com.looptask.college;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.college.dto.StudentVerificationItem;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Map;

/**
 * Handles manual college verification onboarding and single-college re-verification requests
 * without email OTP delivery.
 */
@Service
public class CollegeVerificationService {

    private final CollegeRepository collegeRepository;
    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final CollegeVerificationHistoryRepository historyRepository;
    private final AuditService auditService;
    private final TransactionTemplate transactionTemplate;

    public CollegeVerificationService(
            CollegeRepository collegeRepository,
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            CollegeVerificationHistoryRepository historyRepository,
            AuditService auditService,
            TransactionTemplate transactionTemplate
    ) {
        this.collegeRepository = collegeRepository;
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.historyRepository = historyRepository;
        this.auditService = auditService;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Records initial pending manual verification history inside an active registration transaction.
     */
    public void prepareManualPendingOnRegistration(User student, College college) {
        historyRepository.save(new CollegeVerificationHistory(
                student.getId(),
                college.getId(),
                CollegeVerificationAction.REQUESTED,
                null,
                student.getId(),
                "Pending manual verification by College Admin."
        ));
    }

    /**
     * Atomically commits the student's new college association and manual verification history first,
     * releasing InnoDB row locks before recording REQUIRES_NEW audit logs.
     */
    public StudentVerificationItem requestCollegeVerification(
            Long studentUserId,
            Long collegeId,
            String ipAddress
    ) {
        ReassignmentOutcome outcome = transactionTemplate.execute(status -> {
            StudentProfile profile = studentProfileRepository.findWithUserByUserIdForUpdate(studentUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
            User student = profile.getUser();

            if (student.getRole() != Role.STUDENT) {
                throw new BusinessException("Only student accounts can request college verification.", HttpStatus.FORBIDDEN);
            }
            if (profile.getCollegeVerificationStatus() == CollegeVerificationStatus.VERIFIED) {
                throw new BusinessException(
                        "You are already verified with a college. A student can belong to only one college at a time.",
                        HttpStatus.CONFLICT
                );
            }
            if (profile.getCollegeVerificationStatus() == CollegeVerificationStatus.PENDING && student.getCollegeId() != null) {
                throw new BusinessException(
                        "You already have an active pending verification request. Duplicate requests are not allowed.",
                        HttpStatus.CONFLICT
                );
            }
            if (profile.getCollegeVerificationStatus() == CollegeVerificationStatus.REJECTED
                    && student.getCollegeId() != null
                    && !student.getCollegeId().equals(collegeId)) {
                throw new BusinessException(
                        "You can request another college only after your previous college association is revoked.",
                        HttpStatus.CONFLICT
                );
            }

            College college = collegeRepository.findById(collegeId)
                    .orElseThrow(() -> new BusinessException("Selected college was not found.", HttpStatus.BAD_REQUEST));
            if (college.getStatus() != CollegeStatus.ACTIVE) {
                throw new BusinessException("Selected college is not active.", HttpStatus.BAD_REQUEST);
            }

            student.assignCollegeId(college.getId());
            profile.updateRequestedCollegeName(college.getName());
            userRepository.save(student);
            StudentProfile saved = studentProfileRepository.save(profile);

            prepareManualPendingOnRegistration(student, college);
            return new ReassignmentOutcome(
                    StudentVerificationItem.from(saved),
                    college.getId(),
                    college.getCode()
            );
        });

        auditService.record(
                studentUserId,
                Role.STUDENT.name(),
                AuditAction.STUDENT_REASSIGNMENT_REQUESTED,
                "STUDENT",
                studentUserId,
                outcome.collegeId(),
                ipAddress,
                Map.of("verificationMode", "MANUAL_ADMIN", "collegeCode", outcome.collegeCode())
        );

        return outcome.item();
    }

    private record ReassignmentOutcome(
            StudentVerificationItem item,
            Long collegeId,
            String collegeCode
    ) {
    }
}
