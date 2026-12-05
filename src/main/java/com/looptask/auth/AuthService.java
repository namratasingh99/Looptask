package com.looptask.auth;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.auth.dto.AcceptCollegeAdminInviteRequest;
import com.looptask.auth.dto.AuthUserResponse;
import com.looptask.auth.dto.ChangePasswordRequest;
import com.looptask.auth.dto.LoginRequest;
import com.looptask.auth.dto.RegisterRequest;
import com.looptask.college.College;
import com.looptask.college.CollegeRepository;
import com.looptask.college.CollegeStatus;
import com.looptask.college.CollegeVerificationService;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;

/**
 * Orchestrates student registration, College Admin invite acceptance, password login,
 * authenticated password updates, and current user session lookup without SMTP dependencies.
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final VerificationTokenRepository verificationTokenRepository;
    private final CollegeRepository collegeRepository;
    private final CollegeVerificationService collegeVerificationService;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final AuditService auditService;
    private final TransactionTemplate transactionTemplate;

    private final int maxFailedLoginAttempts;
    private final long accountLockMinutes;

    public AuthService(
            UserRepository userRepository,
            StudentProfileRepository studentProfileRepository,
            VerificationTokenRepository verificationTokenRepository,
            CollegeRepository collegeRepository,
            CollegeVerificationService collegeVerificationService,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            AuditService auditService,
            TransactionTemplate transactionTemplate,
            @org.springframework.beans.factory.annotation.Value("${looptask.auth.max-failed-login-attempts:5}") int maxFailedLoginAttempts,
            @org.springframework.beans.factory.annotation.Value("${looptask.auth.account-lock-minutes:15}") long accountLockMinutes
    ) {
        this.userRepository = userRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.verificationTokenRepository = verificationTokenRepository;
        this.collegeRepository = collegeRepository;
        this.collegeVerificationService = collegeVerificationService;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.auditService = auditService;
        this.transactionTemplate = transactionTemplate;
        this.maxFailedLoginAttempts = maxFailedLoginAttempts;
        this.accountLockMinutes = accountLockMinutes;
    }

    public AuthUserResponse registerStudent(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        String fullName = request.fullName().trim();

        AuthUserResponse created = transactionTemplate.execute(status -> {
            if (userRepository.existsByEmailIgnoreCase(email)) {
                throw new BusinessException("An account with this email already exists.", HttpStatus.CONFLICT);
            }

            College college = collegeRepository.findById(request.collegeId())
                    .orElseThrow(() -> new BusinessException("Selected college was not found.", HttpStatus.BAD_REQUEST));
            if (college.getStatus() != CollegeStatus.ACTIVE) {
                throw new BusinessException("Selected college is not active.", HttpStatus.BAD_REQUEST);
            }

            String passwordHash = passwordEncoder.encode(request.password());

            // Role and college verification status are strictly assigned by the server.
            // Students become ACTIVE immediately and obtain college verification manually via College Admin.
            User user = new User(email, passwordHash, Role.STUDENT, college.getId());
            user.markEmailVerified();
            User savedUser = userRepository.save(user);

            StudentProfile profile = studentProfileRepository.save(
                    new StudentProfile(savedUser, fullName, college.getName())
            );
            collegeVerificationService.prepareManualPendingOnRegistration(savedUser, college);

            return toAuthUserResponse(savedUser, profile, college);
        });

        log.info("Registered ACTIVE student id={} for collegeId={} (collegeVerification=PENDING)",
                created.id(), created.collegeId());
        return created;
    }

    public AuthUserResponse acceptCollegeAdminInvite(AcceptCollegeAdminInviteRequest request, String ipAddress) {
        String tokenHash = TokenHashUtil.sha256Hex(request.token().trim());
        Instant now = Instant.now();

        AuthUserResponse created = transactionTemplate.execute(status -> {
            VerificationToken invite = verificationTokenRepository
                    .findByTokenHashAndTokenType(tokenHash, TokenType.COLLEGE_ADMIN_INVITE)
                    .orElseThrow(() -> new BusinessException("Invalid or expired invitation token.", HttpStatus.BAD_REQUEST));

            if (invite.isUsed() || invite.isExpiredAt(now)
                    || invite.getTargetEmail() == null || invite.getTargetCollegeId() == null) {
                throw new BusinessException("Invalid or expired invitation token.", HttpStatus.BAD_REQUEST);
            }

            String email = normalizeEmail(invite.getTargetEmail());
            if (userRepository.existsByEmailIgnoreCase(email)) {
                throw new BusinessException("An account with this email already exists.", HttpStatus.CONFLICT);
            }

            College college = collegeRepository.findById(invite.getTargetCollegeId())
                    .orElseThrow(() -> new BusinessException("Assigned college was not found.", HttpStatus.BAD_REQUEST));
            if (college.getStatus() != CollegeStatus.ACTIVE) {
                throw new BusinessException("Assigned college is not currently active.", HttpStatus.BAD_REQUEST);
            }

            User admin = new User(
                    email,
                    passwordEncoder.encode(request.password()),
                    Role.COLLEGE_ADMIN,
                    college.getId()
            );
            admin.markEmailVerified();
            User savedAdmin = userRepository.save(admin);

            invite.attachUser(savedAdmin);
            invite.markUsed(now);
            verificationTokenRepository.save(invite);

            return new AuthUserResponse(
                    savedAdmin.getId(),
                    invite.getTargetFullName(),
                    savedAdmin.getEmail(),
                    savedAdmin.getRole(),
                    savedAdmin.getAccountStatus(),
                    savedAdmin.isEmailVerified(),
                    college.getId(),
                    college.getName(),
                    null,
                    null,
                    false,
                    false,
                    null,
                    null
            );
        });

        auditService.record(
                created.id(),
                Role.COLLEGE_ADMIN.name(),
                AuditAction.COLLEGE_ADMIN_ACCEPTED,
                "COLLEGE",
                created.collegeId(),
                created.collegeId(),
                ipAddress,
                Map.of("email", created.email())
        );
        log.info("Activated invited COLLEGE_ADMIN id={} for collegeId={}", created.id(), created.collegeId());

        return created;
    }

    public LoginResult authenticate(LoginRequest request) {
        String email = normalizeEmail(request.email());
        Instant now = Instant.now();

        User preCheckUser = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (preCheckUser != null && preCheckUser.isLockedAt(now)) {
            throw new BusinessException(
                    "Too many failed login attempts. Please try again later.",
                    HttpStatus.TOO_MANY_REQUESTS
            );
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, request.password())
            );
        } catch (AuthenticationException ex) {
            recordFailedLoginAttempt(email, now);
            throw new BusinessException("Invalid email or password.", HttpStatus.UNAUTHORIZED);
        }

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new BusinessException("Invalid email or password.", HttpStatus.UNAUTHORIZED));

        if (user.getAccountStatus() == AccountStatus.DELETED) {
            throw new BusinessException("This account has been deleted.", HttpStatus.FORBIDDEN);
        }
        if (user.getAccountStatus() == AccountStatus.SUSPENDED) {
            throw new BusinessException("Your account has been suspended.", HttpStatus.FORBIDDEN);
        }

        AuthUserResponse userResponse = transactionTemplate.execute(status -> {
            User managedUser = userRepository.findById(user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found."));
            if (managedUser.getAccountStatus() == AccountStatus.PENDING_EMAIL) {
                managedUser.markEmailVerified();
            }
            managedUser.recordSuccessfulLogin(now);
            userRepository.save(managedUser);
            return buildAuthUserResponse(managedUser);
        });

        return new LoginResult(authentication, userResponse);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user record not found."));

        if (user.getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException("Only active accounts can change passwords.", HttpStatus.FORBIDDEN);
        }
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BusinessException("Current password is incorrect.", HttpStatus.UNAUTHORIZED);
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BusinessException("New password must be different from your current password.", HttpStatus.BAD_REQUEST);
        }

        user.updatePasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        log.info("Updated password for authenticated user id={}", user.getId());
    }

    @Transactional(readOnly = true)
    public AuthUserResponse getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user record not found."));
        return buildAuthUserResponse(user);
    }

    private void recordFailedLoginAttempt(String email, Instant now) {
        transactionTemplate.executeWithoutResult(status ->
                userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
                    user.recordFailedLogin(maxFailedLoginAttempts, accountLockMinutes, now);
                    userRepository.save(user);
                })
        );
    }

    private AuthUserResponse buildAuthUserResponse(User user) {
        StudentProfile profile = user.getRole() == Role.STUDENT
                ? studentProfileRepository.findById(user.getId()).orElse(null)
                : null;
        College college = user.getCollegeId() != null
                ? collegeRepository.findById(user.getCollegeId()).orElse(null)
                : null;
        return toAuthUserResponse(user, profile, college);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private AuthUserResponse toAuthUserResponse(
            User user,
            StudentProfile profile,
            College college
    ) {
        String resolvedName = profile != null ? profile.getFullName() : null;
        if (resolvedName == null && user.getRole() == Role.COLLEGE_ADMIN) {
            resolvedName = verificationTokenRepository
                    .findTopByUserIdAndTokenTypeOrderByCreatedAtDesc(user.getId(), TokenType.COLLEGE_ADMIN_INVITE)
                    .map(VerificationToken::getTargetFullName)
                    .orElse("College Admin");
        }
        String collegeName = college != null
                ? college.getName()
                : (profile != null ? profile.getRequestedCollegeName() : null);

        return new AuthUserResponse(
                user.getId(),
                resolvedName,
                user.getEmail(),
                user.getRole(),
                user.getAccountStatus(),
                user.isEmailVerified(),
                user.getCollegeId(),
                collegeName,
                profile != null ? profile.getCollegeVerificationStatus() : null,
                profile != null ? profile.getVerificationMethod() : null,
                false,
                profile != null && profile.isManualFallbackRequested(),
                profile != null ? profile.getVerificationNote() : null,
                profile != null ? profile.getRevocationReason() : null
        );
    }

    public record LoginResult(Authentication authentication, AuthUserResponse user) {
    }
}
