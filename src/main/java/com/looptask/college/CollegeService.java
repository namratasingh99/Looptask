package com.looptask.college;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.auth.TokenHashUtil;
import com.looptask.auth.TokenType;
import com.looptask.auth.VerificationToken;
import com.looptask.auth.VerificationTokenRepository;
import com.looptask.college.dto.CollegeAdminInviteResponse;
import com.looptask.college.dto.CollegeResponse;
import com.looptask.college.dto.CollegeStatsResponse;
import com.looptask.college.dto.CreateCollegeRequest;
import com.looptask.college.dto.InviteCollegeAdminRequest;
import com.looptask.college.dto.StudentVerificationItem;
import com.looptask.college.dto.VerificationHistoryItem;
import com.looptask.common.PageResponse;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.notification.NotificationService;
import com.looptask.notification.NotificationType;
import com.looptask.security.CustomUserDetails;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.student.VerificationMethod;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Manages colleges, email-domain configuration, College Admin invitations,
 * college-scoped student verification/revocation, history, and statistics.
 */
@Service
public class CollegeService {

    private final CollegeRepository collegeRepository;
    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final CollegeEmailOtpRepository otpRepository;
    private final CollegeVerificationHistoryRepository historyRepository;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final String appBaseUrl;
    private final long inviteTokenTtlHours;

    public CollegeService(
            CollegeRepository collegeRepository,
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            VerificationTokenRepository verificationTokenRepository,
            CollegeEmailOtpRepository otpRepository,
            CollegeVerificationHistoryRepository historyRepository,
            AuditService auditService,
            NotificationService notificationService,
            @Value("${looptask.app.base-url:http://localhost:8080}") String appBaseUrl,
            @Value("${looptask.auth.invite-token-ttl-hours:48}") long inviteTokenTtlHours
    ) {
        this.collegeRepository = collegeRepository;
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.otpRepository = otpRepository;
        this.historyRepository = historyRepository;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.appBaseUrl = appBaseUrl;
        this.inviteTokenTtlHours = inviteTokenTtlHours;
    }

    @Transactional(readOnly = true)
    public List<CollegeResponse> listActiveColleges() {
        return collegeRepository.findByStatusOrderByNameAsc(CollegeStatus.ACTIVE)
                .stream()
                .map(CollegeResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<CollegeResponse> listColleges(CollegeStatus status, Pageable pageable) {
        Page<College> page = status == null
                ? collegeRepository.findAllByOrderByCreatedAtDesc(pageable)
                : collegeRepository.findByStatusOrderByCreatedAtDesc(status, pageable);
        return PageResponse.from(page.map(CollegeResponse::from));
    }

    @Transactional
    public CollegeResponse createCollege(CreateCollegeRequest request, CustomUserDetails actor, String ipAddress) {
        String name = request.name().trim();
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        String emailDomain = parseDomainOrThrow(request.emailDomain());

        if (collegeRepository.existsByNameIgnoreCase(name)) {
            throw new BusinessException("A college with this name already exists.", HttpStatus.CONFLICT);
        }
        if (collegeRepository.existsByCodeIgnoreCase(code)) {
            throw new BusinessException("A college with this code already exists.", HttpStatus.CONFLICT);
        }

        CollegeStatus initialStatus = request.status() != null ? request.status() : CollegeStatus.ACTIVE;
        College saved = collegeRepository.save(new College(
                name, code, emailDomain, request.city().trim(), request.state().trim(), initialStatus
        ));

        auditService.record(
                actor.getUserId(),
                actor.getRole().name(),
                AuditAction.COLLEGE_CREATED,
                "COLLEGE",
                saved.getId(),
                saved.getId(),
                ipAddress,
                Map.of("code", saved.getCode(), "status", saved.getStatus().name())
        );

        return CollegeResponse.from(saved);
    }

    @Transactional
    public CollegeResponse updateCollegeStatus(
            Long collegeId,
            CollegeStatus newStatus,
            CustomUserDetails actor,
            String ipAddress
    ) {
        College college = collegeRepository.findById(collegeId)
                .orElseThrow(() -> new ResourceNotFoundException("College not found."));
        CollegeStatus previousStatus = college.getStatus();
        college.updateStatus(newStatus);
        College saved = collegeRepository.save(college);

        auditService.record(
                actor.getUserId(),
                actor.getRole().name(),
                AuditAction.COLLEGE_STATUS_CHANGED,
                "COLLEGE",
                saved.getId(),
                saved.getId(),
                ipAddress,
                Map.of("from", previousStatus.name(), "to", newStatus.name())
        );

        return CollegeResponse.from(saved);
    }

    @Transactional
    public CollegeResponse updateCollegeEmailDomain(
            Long collegeId,
            String rawDomain,
            CustomUserDetails actor,
            String ipAddress
    ) {
        College college = collegeRepository.findById(collegeId)
                .orElseThrow(() -> new ResourceNotFoundException("College not found."));

        String normalizedDomain = parseDomainOrThrow(rawDomain);
        college.updateEmailDomain(normalizedDomain);
        College saved = collegeRepository.save(college);

        auditService.record(
                actor.getUserId(),
                actor.getRole().name(),
                AuditAction.COLLEGE_EMAIL_DOMAIN_UPDATED,
                "COLLEGE",
                saved.getId(),
                saved.getId(),
                ipAddress,
                Map.of("emailDomain", normalizedDomain != null ? normalizedDomain : "")
        );

        return CollegeResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<CollegeStatsResponse> listCollegeStatistics() {
        return collegeRepository.findAll(Sort.by(Sort.Direction.ASC, "name"))
                .stream()
                .map(c -> CollegeStatsResponse.of(
                        c,
                        studentProfileRepository.countByUserCollegeId(c.getId()),
                        studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatusAndVerificationMethod(
                                c.getId(), CollegeVerificationStatus.VERIFIED, VerificationMethod.EMAIL_OTP),
                        studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatusAndVerificationMethod(
                                c.getId(), CollegeVerificationStatus.VERIFIED, VerificationMethod.MANUAL_ADMIN),
                        studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatus(
                                c.getId(), CollegeVerificationStatus.PENDING),
                        studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatus(
                                c.getId(), CollegeVerificationStatus.REJECTED),
                        studentProfileRepository.countRevokedStudentsByCollegeId(c.getId())
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<StudentVerificationItem> listUnassignedStudents(Pageable pageable) {
        return PageResponse.from(
                studentProfileRepository.findByUserCollegeIdIsNullOrderByCreatedAtDesc(pageable)
                        .map(StudentVerificationItem::from)
        );
    }

    @Transactional
    public StudentVerificationItem assignStudentToCollege(
            Long collegeId,
            Long studentUserId,
            CustomUserDetails actor,
            String ipAddress
    ) {
        College college = collegeRepository.findById(collegeId)
                .orElseThrow(() -> new ResourceNotFoundException("College not found."));
        if (college.getStatus() != CollegeStatus.ACTIVE) {
            throw new BusinessException("Students can only be assigned to an ACTIVE college.", HttpStatus.BAD_REQUEST);
        }

        StudentProfile profile = studentProfileRepository.findWithUserByUserIdForUpdate(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        User studentUser = profile.getUser();
        if (studentUser.getRole() != Role.STUDENT) {
            throw new BusinessException("Target user is not a student account.", HttpStatus.BAD_REQUEST);
        }
        if (studentUser.getCollegeId() != null) {
            throw new BusinessException(
                    "Student already belongs to a college. Previous association must be revoked first.",
                    HttpStatus.CONFLICT
            );
        }

        studentUser.assignCollegeId(college.getId());
        profile.updateRequestedCollegeName(college.getName());
        userRepository.save(studentUser);
        StudentProfile savedProfile = studentProfileRepository.save(profile);

        auditService.record(
                actor.getUserId(),
                actor.getRole().name(),
                AuditAction.STUDENT_MATCHED_TO_COLLEGE,
                "STUDENT",
                studentUserId,
                college.getId(),
                ipAddress,
                Map.of("collegeCode", college.getCode())
        );

        return StudentVerificationItem.from(savedProfile);
    }

    @Transactional
    public CollegeAdminInviteResponse inviteCollegeAdmin(
            InviteCollegeAdminRequest request,
            CustomUserDetails actor,
            String ipAddress
    ) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String fullName = request.fullName().trim();

        College college = collegeRepository.findById(request.collegeId())
                .orElseThrow(() -> new ResourceNotFoundException("College not found."));
        if (college.getStatus() != CollegeStatus.ACTIVE) {
            throw new BusinessException("College Admins can only be invited for an ACTIVE college.", HttpStatus.BAD_REQUEST);
        }
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessException("An account with this email already exists.", HttpStatus.CONFLICT);
        }

        verificationTokenRepository.invalidateUnusedInvites(email, TokenType.COLLEGE_ADMIN_INVITE, Instant.now());

        String rawToken = TokenHashUtil.generateRawToken();
        String tokenHash = TokenHashUtil.sha256Hex(rawToken);
        Instant expiresAt = Instant.now().plusSeconds(inviteTokenTtlHours * 3600);

        verificationTokenRepository.save(VerificationToken.collegeAdminInvite(
                tokenHash, email, fullName, college.getId(), expiresAt
        ));

        String encodedToken = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        String inviteUrl = appBaseUrl + "/pages/accept-invite.html?token=" + encodedToken;

        auditService.record(
                actor.getUserId(),
                actor.getRole().name(),
                AuditAction.COLLEGE_ADMIN_INVITED,
                "COLLEGE",
                college.getId(),
                college.getId(),
                ipAddress,
                Map.of("invitedEmail", email)
        );
        return new CollegeAdminInviteResponse(email, college.getName(), inviteUrl, expiresAt);
    }

    @Transactional(readOnly = true)
    public PageResponse<StudentVerificationItem> listCollegeStudents(
            Long adminCollegeId,
            CollegeStudentFilter filter,
            Pageable pageable
    ) {
        return listCollegeStudents(adminCollegeId, filter, null, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<StudentVerificationItem> listCollegeStudents(
            Long adminCollegeId,
            CollegeStudentFilter filter,
            String searchQuery,
            Pageable pageable
    ) {
        if (adminCollegeId == null) {
            throw new AccessDeniedException("College Admin is not associated with an authorized college.");
        }
        CollegeStudentFilter effectiveFilter = filter != null ? filter : CollegeStudentFilter.ALL;
        String cleanQuery = StringUtils.hasText(searchQuery) ? searchQuery.trim() : null;
        if (cleanQuery != null && effectiveFilter != CollegeStudentFilter.REVOKED) {
            CollegeVerificationStatus status = switch (effectiveFilter) {
                case AUTO_VERIFIED, MANUAL_VERIFIED -> CollegeVerificationStatus.VERIFIED;
                case PENDING -> CollegeVerificationStatus.PENDING;
                case REJECTED -> CollegeVerificationStatus.REJECTED;
                case ALL, REVOKED -> null;
            };
            VerificationMethod method = switch (effectiveFilter) {
                case AUTO_VERIFIED -> VerificationMethod.EMAIL_OTP;
                case MANUAL_VERIFIED -> VerificationMethod.MANUAL_ADMIN;
                default -> null;
            };
            return PageResponse.from(
                    studentProfileRepository.searchCollegeStudents(adminCollegeId, cleanQuery, status, method, pageable)
                            .map(StudentVerificationItem::from)
            );
        }
        Page<StudentProfile> page = switch (effectiveFilter) {
            case ALL -> studentProfileRepository.findByUserCollegeIdOrderByCreatedAtDesc(adminCollegeId, pageable);
            case AUTO_VERIFIED -> studentProfileRepository
                    .findByUserCollegeIdAndCollegeVerificationStatusAndVerificationMethodOrderByCreatedAtDesc(
                            adminCollegeId, CollegeVerificationStatus.VERIFIED, VerificationMethod.EMAIL_OTP, pageable);
            case MANUAL_VERIFIED -> studentProfileRepository
                    .findByUserCollegeIdAndCollegeVerificationStatusAndVerificationMethodOrderByCreatedAtDesc(
                            adminCollegeId, CollegeVerificationStatus.VERIFIED, VerificationMethod.MANUAL_ADMIN, pageable);
            case PENDING -> studentProfileRepository
                    .findByUserCollegeIdAndCollegeVerificationStatusOrderByCreatedAtDesc(
                            adminCollegeId, CollegeVerificationStatus.PENDING, pageable);
            case REJECTED -> studentProfileRepository
                    .findByUserCollegeIdAndCollegeVerificationStatusOrderByCreatedAtDesc(
                            adminCollegeId, CollegeVerificationStatus.REJECTED, pageable);
            case REVOKED -> studentProfileRepository.findRevokedStudentsByCollegeId(adminCollegeId, pageable);
        };
        return PageResponse.from(page.map(StudentVerificationItem::from));
    }

    @Transactional
    public StudentVerificationItem decideStudentVerification(
            CustomUserDetails collegeAdmin,
            Long studentUserId,
            CollegeVerificationStatus decision,
            String note,
            String ipAddress
    ) {
        if (decision != CollegeVerificationStatus.VERIFIED && decision != CollegeVerificationStatus.REJECTED) {
            throw new BusinessException("Verification decision must be VERIFIED or REJECTED.", HttpStatus.BAD_REQUEST);
        }
        Long adminCollegeId = collegeAdmin.getCollegeId();
        if (adminCollegeId == null) {
            throw new AccessDeniedException("College Admin is not associated with an authorized college.");
        }

        StudentProfile profile = studentProfileRepository.findWithUserByUserIdForUpdate(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        User student = profile.getUser();
        if (student.getRole() != Role.STUDENT) {
            throw new BusinessException("Target account is not a student.", HttpStatus.BAD_REQUEST);
        }

        assertStudentBelongsToCollege(collegeAdmin, student, adminCollegeId, studentUserId, ipAddress);

        if (decision == CollegeVerificationStatus.VERIFIED
                && profile.getCollegeVerificationStatus() == CollegeVerificationStatus.VERIFIED) {
            throw new BusinessException("Student is already verified with this college.", HttpStatus.CONFLICT);
        }
        if (decision == CollegeVerificationStatus.REJECTED
                && profile.getCollegeVerificationStatus() != CollegeVerificationStatus.PENDING) {
            throw new BusinessException("Only pending verification requests can be rejected.", HttpStatus.BAD_REQUEST);
        }

        String cleanNote = StringUtils.hasText(note) ? note.trim() : null;
        if (decision == CollegeVerificationStatus.REJECTED && !StringUtils.hasText(cleanNote)) {
            throw new BusinessException("A rejection reason is required.", HttpStatus.BAD_REQUEST);
        }

        Instant now = Instant.now();
        otpRepository.invalidateAllActiveForUser(studentUserId, now);
        profile.updateCollegeVerification(decision, collegeAdmin.getUserId(), cleanNote, now);
        StudentProfile saved = studentProfileRepository.save(profile);

        CollegeVerificationAction historyAction = decision == CollegeVerificationStatus.VERIFIED
                ? CollegeVerificationAction.MANUALLY_APPROVED
                : CollegeVerificationAction.REJECTED;
        historyRepository.save(new CollegeVerificationHistory(
                studentUserId,
                adminCollegeId,
                historyAction,
                decision == CollegeVerificationStatus.VERIFIED ? VerificationMethod.MANUAL_ADMIN : null,
                collegeAdmin.getUserId(),
                cleanNote
        ));

        AuditAction auditAction = decision == CollegeVerificationStatus.VERIFIED
                ? AuditAction.STUDENT_COLLEGE_VERIFIED
                : AuditAction.STUDENT_COLLEGE_REJECTED;
        auditService.record(
                collegeAdmin.getUserId(),
                collegeAdmin.getRole().name(),
                auditAction,
                "STUDENT",
                studentUserId,
                adminCollegeId,
                ipAddress,
                cleanNote != null ? Map.of("note", cleanNote) : Map.of()
        );

        notificationService.notify(
                studentUserId,
                NotificationType.COLLEGE_VERIFICATION,
                decision == CollegeVerificationStatus.VERIFIED
                        ? "College verification approved"
                        : "College verification rejected",
                decision == CollegeVerificationStatus.VERIFIED
                        ? "Your College Admin verified your association with " + saved.getRequestedCollegeName() + "."
                        : "Your College Admin rejected your verification request: " + cleanNote,
                "/pages/profile.html"
        );

        return StudentVerificationItem.from(saved);
    }

    @Transactional
    public StudentVerificationItem revokeStudent(
            CustomUserDetails collegeAdmin,
            Long studentUserId,
            String reason,
            String ipAddress
    ) {
        Long adminCollegeId = collegeAdmin.getCollegeId();
        if (adminCollegeId == null) {
            throw new AccessDeniedException("College Admin is not associated with an authorized college.");
        }

        StudentProfile profile = studentProfileRepository.findWithUserByUserIdForUpdate(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        User student = profile.getUser();
        if (student.getRole() != Role.STUDENT) {
            throw new BusinessException("Target account is not a student.", HttpStatus.BAD_REQUEST);
        }

        assertStudentBelongsToCollege(collegeAdmin, student, adminCollegeId, studentUserId, ipAddress);

        String cleanReason = reason.trim();
        Instant now = Instant.now();
        otpRepository.invalidateAllActiveForUser(studentUserId, now);

        // Preserve the LoopTask user account; revoke only the college association & verification.
        student.assignCollegeId(null);
        profile.revokeCollegeVerification(adminCollegeId, collegeAdmin.getUserId(), cleanReason, now);
        userRepository.save(student);
        StudentProfile saved = studentProfileRepository.save(profile);

        historyRepository.save(new CollegeVerificationHistory(
                studentUserId,
                adminCollegeId,
                CollegeVerificationAction.REVOKED,
                null,
                collegeAdmin.getUserId(),
                cleanReason
        ));

        auditService.record(
                collegeAdmin.getUserId(),
                collegeAdmin.getRole().name(),
                AuditAction.STUDENT_COLLEGE_REVOKED,
                "STUDENT",
                studentUserId,
                adminCollegeId,
                ipAddress,
                Map.of("reason", cleanReason, "revokedBy", collegeAdmin.getUserId(), "revokedAt", now.toString())
        );

        notificationService.notify(
                studentUserId,
                NotificationType.COLLEGE_VERIFICATION,
                "College association revoked",
                "Your association with " + saved.getRequestedCollegeName() + " was revoked: " + cleanReason,
                "/pages/profile.html"
        );

        return StudentVerificationItem.from(saved);
    }

    @Transactional(readOnly = true)
    public List<VerificationHistoryItem> getStudentVerificationHistoryForCollege(
            CustomUserDetails collegeAdmin,
            Long studentUserId,
            String ipAddress
    ) {
        Long adminCollegeId = collegeAdmin.getCollegeId();
        if (adminCollegeId == null) {
            throw new AccessDeniedException("College Admin is not associated with an authorized college.");
        }

        StudentProfile profile = studentProfileRepository.findWithUserByUserId(studentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        User student = profile.getUser();

        boolean currentlyAssociated = adminCollegeId.equals(student.getCollegeId());
        boolean hasHistoryWithCollege = historyRepository.existsByStudentUserIdAndCollegeId(studentUserId, adminCollegeId);
        if (!currentlyAssociated && !hasHistoryWithCollege) {
            auditService.record(
                    collegeAdmin.getUserId(),
                    collegeAdmin.getRole().name(),
                    AuditAction.CROSS_COLLEGE_ACCESS_DENIED,
                    "STUDENT",
                    studentUserId,
                    adminCollegeId,
                    ipAddress,
                    Map.of("targetCollegeId", String.valueOf(student.getCollegeId()))
            );
            throw new AccessDeniedException("You are not authorized to view history for students outside your college.");
        }

        return historyRepository.findByStudentUserIdAndCollegeIdOrderByCreatedAtDesc(studentUserId, adminCollegeId)
                .stream()
                .map(VerificationHistoryItem::from)
                .toList();
    }

    private void assertStudentBelongsToCollege(
            CustomUserDetails collegeAdmin,
            User student,
            Long adminCollegeId,
            Long studentUserId,
            String ipAddress
    ) {
        if (student.getCollegeId() == null || !student.getCollegeId().equals(adminCollegeId)) {
            auditService.record(
                    collegeAdmin.getUserId(),
                    collegeAdmin.getRole().name(),
                    AuditAction.CROSS_COLLEGE_ACCESS_DENIED,
                    "STUDENT",
                    studentUserId,
                    adminCollegeId,
                    ipAddress,
                    Map.of("targetCollegeId", String.valueOf(student.getCollegeId()))
            );
            throw new AccessDeniedException("You are not authorized to manage students outside your assigned college.");
        }
    }

    private String parseDomainOrThrow(String rawDomain) {
        try {
            return EmailDomainMatcher.normalizeConfiguredDomain(rawDomain);
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }
}
