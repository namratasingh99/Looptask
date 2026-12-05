package com.looptask.account;

import com.looptask.account.dto.AdminDeletionRequestResponse;
import com.looptask.account.dto.CollegeAdminDeletionRequestPayload;
import com.looptask.account.dto.DeleteStudentAccountRequest;
import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.auth.TokenHashUtil;
import com.looptask.auth.TokenType;
import com.looptask.auth.VerificationToken;
import com.looptask.auth.VerificationTokenRepository;
import com.looptask.college.College;
import com.looptask.college.CollegeEmailOtpRepository;
import com.looptask.college.CollegeRepository;
import com.looptask.common.PageResponse;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.notification.NotificationRepository;
import com.looptask.notification.NotificationService;
import com.looptask.notification.NotificationType;
import com.looptask.security.CustomUserDetails;
import com.looptask.skill.StudentSkillRepository;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Orchestrates safe soft-deletion and anonymization for Students and controlled
 * Super-Admin-approved deletion requests for College Administrators.
 */
@Service
public class AccountDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionService.class);

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final CollegeEmailOtpRepository collegeEmailOtpRepository;
    private final NotificationRepository notificationRepository;
    private final StudentSkillRepository studentSkillRepository;
    private final CollegeRepository collegeRepository;
    private final AdminDeletionRequestRepository deletionRequestRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final ObjectProvider<SessionRegistry> sessionRegistryProvider;
    private final TransactionTemplate transactionTemplate;
    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();
    private final CookieClearingLogoutHandler cookieClearingHandler = new CookieClearingLogoutHandler("LOOPTASK_SID");

    public AccountDeletionService(
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            VerificationTokenRepository verificationTokenRepository,
            CollegeEmailOtpRepository collegeEmailOtpRepository,
            NotificationRepository notificationRepository,
            StudentSkillRepository studentSkillRepository,
            CollegeRepository collegeRepository,
            AdminDeletionRequestRepository deletionRequestRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            NotificationService notificationService,
            ObjectProvider<SessionRegistry> sessionRegistryProvider,
            TransactionTemplate transactionTemplate
    ) {
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.collegeEmailOtpRepository = collegeEmailOtpRepository;
        this.notificationRepository = notificationRepository;
        this.studentSkillRepository = studentSkillRepository;
        this.collegeRepository = collegeRepository;
        this.deletionRequestRepository = deletionRequestRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.sessionRegistryProvider = sessionRegistryProvider;
        this.transactionTemplate = transactionTemplate;
    }

    public void deleteStudentAccount(
            Long studentUserId,
            DeleteStudentAccountRequest request,
            String ipAddress,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse,
            Authentication authentication
    ) {
        Instant now = Instant.now();
        String scrambledHash = passwordEncoder.encode("DEL-" + TokenHashUtil.generateRawToken());

        Long collegeId = transactionTemplate.execute(status -> {
            User user = userRepository.findById(studentUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("User account not found."));
            if (user.getRole() != Role.STUDENT) {
                throw new BusinessException("Only student accounts can use student self-deletion.", HttpStatus.FORBIDDEN);
            }
            if (user.getAccountStatus() == AccountStatus.DELETED) {
                throw new BusinessException("This account has already been deleted.", HttpStatus.CONFLICT);
            }
            if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
                throw new BusinessException("Current password is incorrect.", HttpStatus.UNAUTHORIZED);
            }

            StudentProfile profile = studentProfileRepository.findById(studentUserId).orElse(null);
            if (profile != null) {
                profile.anonymizeForAccountDeletion(studentUserId);
                studentProfileRepository.save(profile);
            }

            user.markDeletedAndAnonymize(anonymizedEmailFor(studentUserId), scrambledHash, now);
            userRepository.save(user);

            verificationTokenRepository.deleteAllByUserId(studentUserId);
            collegeEmailOtpRepository.deleteAllByUserId(studentUserId);
            notificationRepository.deleteAllByRecipientUserId(studentUserId);
            studentSkillRepository.deleteAllByStudentUserId(studentUserId);

            return user.getCollegeId();
        });

        expireAllSessionsForUser(studentUserId);
        if (httpRequest != null && httpResponse != null) {
            logoutHandler.logout(httpRequest, httpResponse, authentication);
            cookieClearingHandler.logout(httpRequest, httpResponse, authentication);
        }

        auditService.record(
                studentUserId,
                Role.STUDENT.name(),
                AuditAction.STUDENT_ACCOUNT_DELETED,
                "USER",
                studentUserId,
                collegeId,
                ipAddress,
                Map.of("anonymized", true, "sharedMarketplaceRecordsPreserved", true)
        );
        log.info("Student account anonymized and soft-deleted for userId={}", studentUserId);
    }

    public AdminDeletionRequestResponse submitCollegeAdminDeletionRequest(
            Long adminUserId,
            CollegeAdminDeletionRequestPayload request,
            String ipAddress,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse,
            Authentication authentication
    ) {
        Instant now = Instant.now();
        String reason = StringUtils.hasText(request.reason()) ? request.reason().trim() : null;

        DeletionSubmissionOutcome outcome = transactionTemplate.execute(status -> {
            User admin = userRepository.findById(adminUserId)
                    .orElseThrow(() -> new ResourceNotFoundException("Administrator account not found."));
            if (admin.getRole() == Role.SUPER_ADMIN) {
                throw new BusinessException("Super Admin accounts cannot be deleted through this workflow.", HttpStatus.FORBIDDEN);
            }
            if (admin.getRole() != Role.COLLEGE_ADMIN || admin.getCollegeId() == null) {
                throw new BusinessException("Only assigned College Administrators can submit this request.", HttpStatus.FORBIDDEN);
            }
            if (admin.getAccountStatus() == AccountStatus.DELETED) {
                throw new BusinessException("This administrator account has already been deleted.", HttpStatus.CONFLICT);
            }
            if (!passwordEncoder.matches(request.currentPassword(), admin.getPasswordHash())) {
                throw new BusinessException("Current password is incorrect.", HttpStatus.UNAUTHORIZED);
            }
            if (deletionRequestRepository.existsByRequesterUserIdAndStatus(adminUserId, AdminDeletionStatus.PENDING)) {
                throw new BusinessException("A deletion request is already pending Super Admin review.", HttpStatus.CONFLICT);
            }

            College college = collegeRepository.findById(admin.getCollegeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Assigned college not found."));

            String adminName = verificationTokenRepository
                    .findTopByUserIdAndTokenTypeOrderByCreatedAtDesc(adminUserId, TokenType.COLLEGE_ADMIN_INVITE)
                    .map(VerificationToken::getTargetFullName)
                    .filter(StringUtils::hasText)
                    .orElse("College Admin #" + adminUserId);

            String adminEmail = admin.getEmail();
            admin.suspendAccount();
            userRepository.save(admin);

            AdminDeletionRequest saved = deletionRequestRepository.save(
                    new AdminDeletionRequest(adminUserId, college.getId(), adminName, adminEmail, reason, now)
            );
            long otherAdmins = userRepository.countByCollegeIdAndRoleAndAccountStatusAndIdNot(
                    college.getId(), Role.COLLEGE_ADMIN, AccountStatus.ACTIVE, adminUserId
            );

            return new DeletionSubmissionOutcome(
                    AdminDeletionRequestResponse.from(saved, college.getName(), otherAdmins, admin.getAccountStatus().name()),
                    saved,
                    college.getName()
            );
        });

        expireAllSessionsForUser(adminUserId);
        if (httpRequest != null && httpResponse != null) {
            logoutHandler.logout(httpRequest, httpResponse, authentication);
            cookieClearingHandler.logout(httpRequest, httpResponse, authentication);
        }

        auditService.record(
                adminUserId,
                Role.COLLEGE_ADMIN.name(),
                AuditAction.ADMIN_DELETION_REQUESTED,
                "ADMIN_DELETION_REQUEST",
                outcome.request().getId(),
                outcome.request().getCollegeId(),
                ipAddress,
                Map.of("collegeName", outcome.collegeName(), "immediateSuspension", true)
        );
        auditService.record(
                adminUserId,
                Role.COLLEGE_ADMIN.name(),
                AuditAction.ADMIN_ACCESS_SUSPENDED,
                "USER",
                adminUserId,
                outcome.request().getCollegeId(),
                ipAddress,
                Map.of("reason", "Suspended automatically upon account deletion request")
        );

        notifySuperAdmins(outcome.request(), outcome.collegeName());
        return outcome.response();
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminDeletionRequestResponse> listDeletionRequests(
            AdminDeletionStatus status,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));
        Page<AdminDeletionRequest> reqPage = status == null
                ? deletionRequestRepository.findAllByOrderByRequestedAtDesc(pageable)
                : deletionRequestRepository.findByStatusOrderByRequestedAtDesc(status, pageable);

        List<AdminDeletionRequest> items = reqPage.getContent();
        Set<Long> collegeIds = items.stream().map(AdminDeletionRequest::getCollegeId).collect(Collectors.toSet());
        Set<Long> userIds = items.stream().map(AdminDeletionRequest::getRequesterUserId).collect(Collectors.toSet());

        Map<Long, String> collegeNames = new HashMap<>();
        if (!collegeIds.isEmpty()) {
            collegeRepository.findAllById(collegeIds).forEach(c -> collegeNames.put(c.getId(), c.getName()));
        }
        Map<Long, AccountStatus> userStatuses = new HashMap<>();
        if (!userIds.isEmpty()) {
            userRepository.findAllById(userIds).forEach(u -> userStatuses.put(u.getId(), u.getAccountStatus()));
        }

        return PageResponse.from(reqPage.map(req -> {
            long otherAdmins = userRepository.countByCollegeIdAndRoleAndAccountStatusAndIdNot(
                    req.getCollegeId(), Role.COLLEGE_ADMIN, AccountStatus.ACTIVE, req.getRequesterUserId()
            );
            AccountStatus userStatus = userStatuses.getOrDefault(req.getRequesterUserId(), AccountStatus.SUSPENDED);
            return AdminDeletionRequestResponse.from(
                    req,
                    collegeNames.getOrDefault(req.getCollegeId(), "College #" + req.getCollegeId()),
                    otherAdmins,
                    userStatus.name()
            );
        }));
    }

    public AdminDeletionRequestResponse approveDeletionRequest(
            Long requestId,
            Long superAdminUserId,
            String note,
            String ipAddress
    ) {
        Instant now = Instant.now();
        String cleanNote = StringUtils.hasText(note) ? note.trim() : null;
        String scrambledHash = passwordEncoder.encode("DEL-" + TokenHashUtil.generateRawToken());

        DecisionOutcome outcome = transactionTemplate.execute(status -> {
            AdminDeletionRequest req = deletionRequestRepository.findById(requestId)
                    .orElseThrow(() -> new ResourceNotFoundException("Deletion request not found."));
            if (req.getStatus() != AdminDeletionStatus.PENDING) {
                throw new BusinessException("Only pending deletion requests can be approved.", HttpStatus.CONFLICT);
            }

            User target = userRepository.findById(req.getRequesterUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Requesting administrator user not found."));
            if (target.getRole() == Role.SUPER_ADMIN) {
                throw new BusinessException("Super Admin accounts cannot be deleted through this workflow.", HttpStatus.FORBIDDEN);
            }
            if (target.getRole() != Role.COLLEGE_ADMIN || target.getCollegeId() == null) {
                throw new BusinessException("Target account is not a college-assigned administrator.", HttpStatus.BAD_REQUEST);
            }

            long otherActiveAdmins = userRepository.countByCollegeIdAndRoleAndAccountStatusAndIdNot(
                    req.getCollegeId(), Role.COLLEGE_ADMIN, AccountStatus.ACTIVE, target.getId()
            );
            if (otherActiveAdmins <= 0) {
                throw new BusinessException(
                        "Cannot approve deletion: this college has no other active College Admin. Invite and activate a replacement College Admin first.",
                        HttpStatus.CONFLICT
                );
            }

            String originalEmail = target.getEmail();
            String originalName = req.getRequesterName();

            req.approve(superAdminUserId, cleanNote, now);
            deletionRequestRepository.save(req);

            target.markDeletedAndAnonymize(anonymizedEmailFor(target.getId()), scrambledHash, now);
            userRepository.save(target);

            verificationTokenRepository.deleteAllByUserId(target.getId());
            notificationRepository.deleteAllByRecipientUserId(target.getId());

            String collegeName = collegeRepository.findById(req.getCollegeId())
                    .map(College::getName)
                    .orElse("College #" + req.getCollegeId());

            return new DecisionOutcome(
                    AdminDeletionRequestResponse.from(req, collegeName, otherActiveAdmins, target.getAccountStatus().name()),
                    req,
                    collegeName,
                    originalName,
                    originalEmail
            );
        });

        expireAllSessionsForUser(outcome.request().getRequesterUserId());

        auditService.record(
                superAdminUserId,
                Role.SUPER_ADMIN.name(),
                AuditAction.ADMIN_DELETION_APPROVED,
                "ADMIN_DELETION_REQUEST",
                outcome.request().getId(),
                outcome.request().getCollegeId(),
                ipAddress,
                Map.of("targetUserId", outcome.request().getRequesterUserId())
        );
        auditService.record(
                superAdminUserId,
                Role.SUPER_ADMIN.name(),
                AuditAction.COLLEGE_ADMIN_DELETED,
                "USER",
                outcome.request().getRequesterUserId(),
                outcome.request().getCollegeId(),
                ipAddress,
                Map.of("anonymized", true)
        );

        return outcome.response();
    }

    public AdminDeletionRequestResponse rejectDeletionRequest(
            Long requestId,
            Long superAdminUserId,
            String note,
            String ipAddress
    ) {
        Instant now = Instant.now();
        String cleanNote = StringUtils.hasText(note) ? note.trim() : null;

        DecisionOutcome outcome = transactionTemplate.execute(status -> {
            AdminDeletionRequest req = deletionRequestRepository.findById(requestId)
                    .orElseThrow(() -> new ResourceNotFoundException("Deletion request not found."));
            if (req.getStatus() != AdminDeletionStatus.PENDING) {
                throw new BusinessException("Only pending deletion requests can be rejected.", HttpStatus.CONFLICT);
            }

            User target = userRepository.findById(req.getRequesterUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Requesting administrator user not found."));
            // Rejection explicitly leaves the requester SUSPENDED until Super Admin runs restore-access.
            req.reject(superAdminUserId, cleanNote, now);
            deletionRequestRepository.save(req);

            String collegeName = collegeRepository.findById(req.getCollegeId())
                    .map(College::getName)
                    .orElse("College #" + req.getCollegeId());
            long otherAdmins = userRepository.countByCollegeIdAndRoleAndAccountStatusAndIdNot(
                    req.getCollegeId(), Role.COLLEGE_ADMIN, AccountStatus.ACTIVE, target.getId()
            );

            return new DecisionOutcome(
                    AdminDeletionRequestResponse.from(req, collegeName, otherAdmins, target.getAccountStatus().name()),
                    req,
                    collegeName,
                    req.getRequesterName(),
                    target.getEmail()
            );
        });

        auditService.record(
                superAdminUserId,
                Role.SUPER_ADMIN.name(),
                AuditAction.ADMIN_DELETION_REJECTED,
                "ADMIN_DELETION_REQUEST",
                outcome.request().getId(),
                outcome.request().getCollegeId(),
                ipAddress,
                Map.of("targetUserId", outcome.request().getRequesterUserId(), "accessRemainsSuspended", true)
        );

        return outcome.response();
    }

    public AdminDeletionRequestResponse restoreRejectedAdminAccess(
            Long requestId,
            Long superAdminUserId,
            String note,
            String ipAddress
    ) {
        String cleanNote = StringUtils.hasText(note) ? note.trim() : null;

        DecisionOutcome outcome = transactionTemplate.execute(status -> {
            AdminDeletionRequest req = deletionRequestRepository.findById(requestId)
                    .orElseThrow(() -> new ResourceNotFoundException("Deletion request not found."));
            if (req.getStatus() != AdminDeletionStatus.REJECTED) {
                throw new BusinessException(
                        "Access restoration is only available for rejected deletion requests.",
                        HttpStatus.CONFLICT
                );
            }

            User target = userRepository.findById(req.getRequesterUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("Administrator account not found."));
            if (target.getRole() != Role.COLLEGE_ADMIN || target.getAccountStatus() == AccountStatus.DELETED) {
                throw new BusinessException("Deleted accounts cannot be restored.", HttpStatus.CONFLICT);
            }
            if (target.getAccountStatus() != AccountStatus.SUSPENDED) {
                throw new BusinessException("Administrator account is already active.", HttpStatus.CONFLICT);
            }

            target.restoreActiveAccess();
            userRepository.save(target);

            String collegeName = collegeRepository.findById(req.getCollegeId())
                    .map(College::getName)
                    .orElse("College #" + req.getCollegeId());
            long otherAdmins = userRepository.countByCollegeIdAndRoleAndAccountStatusAndIdNot(
                    req.getCollegeId(), Role.COLLEGE_ADMIN, AccountStatus.ACTIVE, target.getId()
            );

            return new DecisionOutcome(
                    AdminDeletionRequestResponse.from(req, collegeName, otherAdmins, target.getAccountStatus().name()),
                    req,
                    collegeName,
                    req.getRequesterName(),
                    target.getEmail()
            );
        });

        auditService.record(
                superAdminUserId,
                Role.SUPER_ADMIN.name(),
                AuditAction.ADMIN_ACCESS_RESTORED,
                "USER",
                outcome.request().getRequesterUserId(),
                outcome.request().getCollegeId(),
                ipAddress,
                Map.of("requestId", outcome.request().getId())
        );

        return outcome.response();
    }

    private void notifySuperAdmins(AdminDeletionRequest req, String collegeName) {
        List<User> superAdmins = userRepository.findByRoleAndAccountStatus(Role.SUPER_ADMIN, AccountStatus.ACTIVE);
        String msg = String.format(
                "%s (%s) for %s requested account deletion at %s. Status: PENDING. Access suspended pending review.",
                req.getRequesterName(), req.getRequesterEmail(), collegeName, req.getRequestedAt()
        );
        for (User sa : superAdmins) {
            notificationService.notify(
                    sa.getId(),
                    NotificationType.ADMIN_DELETION_REQUEST,
                    "College Admin Deletion Request: " + collegeName,
                    msg,
                    "/pages/super-admin.html#deletion-requests"
            );
        }
    }

    private void expireAllSessionsForUser(Long userId) {
        SessionRegistry registry = sessionRegistryProvider.getIfAvailable();
        if (registry == null) {
            return;
        }
        for (Object principal : registry.getAllPrincipals()) {
            if (principal instanceof CustomUserDetails details && Objects.equals(details.getUserId(), userId)) {
                for (SessionInformation session : registry.getAllSessions(principal, false)) {
                    session.expireNow();
                }
            }
        }
    }

    private String anonymizedEmailFor(Long userId) {
        return "deleted-user-" + userId + "@deleted.looptask.local";
    }

    private record DeletionSubmissionOutcome(
            AdminDeletionRequestResponse response,
            AdminDeletionRequest request,
            String collegeName
    ) {
    }

    private record DecisionOutcome(
            AdminDeletionRequestResponse response,
            AdminDeletionRequest request,
            String collegeName,
            String recipientName,
            String recipientEmail
    ) {
    }
}
