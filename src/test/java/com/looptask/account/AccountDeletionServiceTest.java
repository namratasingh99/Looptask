package com.looptask.account;

import com.looptask.account.dto.AdminDeletionRequestResponse;
import com.looptask.account.dto.CollegeAdminDeletionRequestPayload;
import com.looptask.account.dto.DeleteStudentAccountRequest;
import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.auth.TokenType;
import com.looptask.auth.VerificationToken;
import com.looptask.auth.VerificationTokenRepository;
import com.looptask.college.College;
import com.looptask.college.CollegeEmailOtpRepository;
import com.looptask.college.CollegeRepository;
import com.looptask.college.CollegeStatus;
import com.looptask.common.exception.BusinessException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountDeletionServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private StudentProfileRepository studentProfileRepository;
    @Mock private VerificationTokenRepository verificationTokenRepository;
    @Mock private CollegeEmailOtpRepository collegeEmailOtpRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private StudentSkillRepository studentSkillRepository;
    @Mock private CollegeRepository collegeRepository;
    @Mock private AdminDeletionRequestRepository deletionRequestRepository;
    @Mock private AuditService auditService;
    @Mock private NotificationService notificationService;
    @Mock private SessionRegistry sessionRegistry;
    @Mock private ObjectProvider<SessionRegistry> sessionRegistryProvider;
    @Mock private TransactionTemplate transactionTemplate;

    private PasswordEncoder passwordEncoder;
    private AccountDeletionService service;

    @BeforeEach
    void setUp() {
        passwordEncoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
        lenient().when(sessionRegistryProvider.getIfAvailable()).thenReturn(sessionRegistry);
        lenient().when(transactionTemplate.execute(any())).thenAnswer(inv -> {
            TransactionCallback<?> cb = inv.getArgument(0);
            return cb.doInTransaction(mock(TransactionStatus.class));
        });
        service = new AccountDeletionService(
                userRepository, studentProfileRepository, verificationTokenRepository,
                collegeEmailOtpRepository, notificationRepository, studentSkillRepository,
                collegeRepository, deletionRequestRepository, passwordEncoder,
                auditService, notificationService, sessionRegistryProvider, transactionTemplate
        );
    }

    @Test
    void studentDeletionAnonymizesPiiClearsEphemeralDataInvalidatesSessionsAndPreservesAccountRow() {
        String hash = passwordEncoder.encode("StrongPass@123");
        User student = new User("aarav@glbitm.ac.in", hash, Role.STUDENT, 1L);
        ReflectionTestUtils.setField(student, "id", 15L);
        ReflectionTestUtils.setField(student, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(student, "emailVerified", true);

        StudentProfile profile = new StudentProfile(student, "Aarav Sharma", "G.L. Bajaj");
        ReflectionTestUtils.setField(profile, "userId", 15L);
        profile.updateProfileDetails("Aarav Sharma", "https://example.com/a.png", "Bio", "B.Tech", "CSE",
                2026, "CGPA 9.0", "https://github.com/a", "https://linkedin.com/in/a", null, "Proj", "Ach", true);

        CustomUserDetails details = new CustomUserDetails(student);
        SessionInformation sessionInfo = new SessionInformation(details, "sid-1", new java.util.Date());
        when(sessionRegistry.getAllPrincipals()).thenReturn(List.of(details));
        when(sessionRegistry.getAllSessions(details, false)).thenReturn(List.of(sessionInfo));

        when(userRepository.findById(15L)).thenReturn(Optional.of(student));
        when(studentProfileRepository.findById(15L)).thenReturn(Optional.of(profile));

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.getSession(true);
        MockHttpServletResponse res = new MockHttpServletResponse();

        service.deleteStudentAccount(
                15L,
                new DeleteStudentAccountRequest("StrongPass@123", true),
                "127.0.0.1",
                req,
                res,
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities())
        );

        assertThat(student.getAccountStatus()).isEqualTo(AccountStatus.DELETED);
        assertThat(student.getEmail()).isEqualTo("deleted-user-15@deleted.looptask.local");
        assertThat(student.isEmailVerified()).isFalse();
        assertThat(student.getDeletedAt()).isNotNull();
        assertThat(passwordEncoder.matches("StrongPass@123", student.getPasswordHash())).isFalse();

        assertThat(profile.getFullName()).isEqualTo("Deleted Student #15");
        assertThat(profile.isPublic()).isFalse();
        assertThat(profile.getBio()).isNull();
        assertThat(profile.getGithubUrl()).isNull();

        assertThat(sessionInfo.isExpired()).isTrue();
        assertThat(req.getSession(false)).isNull();

        verify(userRepository, never()).delete(any());
        verify(studentProfileRepository, never()).delete(any(StudentProfile.class));
        verify(verificationTokenRepository).deleteAllByUserId(15L);
        verify(collegeEmailOtpRepository).deleteAllByUserId(15L);
        verify(notificationRepository).deleteAllByRecipientUserId(15L);
        verify(studentSkillRepository).deleteAllByStudentUserId(15L);
        verify(auditService).record(eq(15L), eq("STUDENT"), eq(AuditAction.STUDENT_ACCOUNT_DELETED),
                eq("USER"), eq(15L), eq(1L), eq("127.0.0.1"), any());
    }

    @Test
    void studentDeletionRejectsIncorrectPasswordAndRepeatedAttempt() {
        User student = new User("aarav@glbitm.ac.in", passwordEncoder.encode("StrongPass@123"), Role.STUDENT, 1L);
        ReflectionTestUtils.setField(student, "id", 15L);
        ReflectionTestUtils.setField(student, "accountStatus", AccountStatus.ACTIVE);
        when(userRepository.findById(15L)).thenReturn(Optional.of(student));

        assertThatThrownBy(() -> service.deleteStudentAccount(
                15L, new DeleteStudentAccountRequest("WrongPass!1", true), "127.0.0.1", null, null, null))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        ReflectionTestUtils.setField(student, "accountStatus", AccountStatus.DELETED);
        assertThatThrownBy(() -> service.deleteStudentAccount(
                15L, new DeleteStudentAccountRequest("StrongPass@123", true), "127.0.0.1", null, null, null))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void collegeAdminDeletionRequestSuspendsImmediatelyNotifiesSuperAdminAndBlocksSoleAdminApproval() {
        User admin = new User("dean@glbitm.ac.in", passwordEncoder.encode("AdminPass@123"), Role.COLLEGE_ADMIN, 1L);
        ReflectionTestUtils.setField(admin, "id", 30L);
        ReflectionTestUtils.setField(admin, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(admin, "emailVerified", true);

        College college = new College("G.L. Bajaj", "GLBITM", "glbitm.ac.in", "Greater Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(college, "id", 1L);

        VerificationToken invite = VerificationToken.collegeAdminInvite(
                "hash", "dean@glbitm.ac.in", "Dr. Dean", 1L, Instant.now().plusSeconds(3600));
        User superAdmin = new User("super@looptask.local", "hash", Role.SUPER_ADMIN, null);
        ReflectionTestUtils.setField(superAdmin, "id", 1L);
        ReflectionTestUtils.setField(superAdmin, "accountStatus", AccountStatus.ACTIVE);

        when(userRepository.findById(30L)).thenReturn(Optional.of(admin));
        when(deletionRequestRepository.existsByRequesterUserIdAndStatus(30L, AdminDeletionStatus.PENDING)).thenReturn(false);
        when(collegeRepository.findById(1L)).thenReturn(Optional.of(college));
        when(verificationTokenRepository.findTopByUserIdAndTokenTypeOrderByCreatedAtDesc(30L, TokenType.COLLEGE_ADMIN_INVITE))
                .thenReturn(Optional.of(invite));
        when(deletionRequestRepository.save(any(AdminDeletionRequest.class))).thenAnswer(inv -> {
            AdminDeletionRequest r = inv.getArgument(0);
            ReflectionTestUtils.setField(r, "id", 77L);
            return r;
        });
        when(userRepository.countByCollegeIdAndRoleAndAccountStatusAndIdNot(1L, Role.COLLEGE_ADMIN, AccountStatus.ACTIVE, 30L))
                .thenReturn(0L);
        when(userRepository.findByRoleAndAccountStatus(Role.SUPER_ADMIN, AccountStatus.ACTIVE))
                .thenReturn(List.of(superAdmin));

        AdminDeletionRequestResponse created = service.submitCollegeAdminDeletionRequest(
                30L, new CollegeAdminDeletionRequestPayload("AdminPass@123", true, "Stepping down"),
                "127.0.0.1", new MockHttpServletRequest(), new MockHttpServletResponse(), null
        );

        assertThat(admin.getAccountStatus()).isEqualTo(AccountStatus.SUSPENDED);
        assertThat(created.status()).isEqualTo(AdminDeletionStatus.PENDING);
        assertThat(created.requesterName()).isEqualTo("Dr. Dean");
        assertThat(created.otherActiveAdminCount()).isZero();

        verify(notificationService).notify(eq(1L), eq(NotificationType.ADMIN_DELETION_REQUEST),
                contains("G.L. Bajaj"), contains("dean@glbitm.ac.in"), eq("/pages/super-admin.html#deletion-requests"));
        verify(auditService).record(eq(30L), eq("COLLEGE_ADMIN"), eq(AuditAction.ADMIN_DELETION_REQUESTED),
                eq("ADMIN_DELETION_REQUEST"), eq(77L), eq(1L), eq("127.0.0.1"), any());

        // Attempting approval while sole admin must fail with 409 Conflict
        AdminDeletionRequest persistedReq = new AdminDeletionRequest(
                30L, 1L, "Dr. Dean", "dean@glbitm.ac.in", "Stepping down", Instant.now());
        ReflectionTestUtils.setField(persistedReq, "id", 77L);
        when(deletionRequestRepository.findById(77L)).thenReturn(Optional.of(persistedReq));

        assertThatThrownBy(() -> service.approveDeletionRequest(77L, 1L, "Approving", "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("replacement College Admin")
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);

        // Once replacement active College Admin exists, approval succeeds and anonymizes
        when(userRepository.countByCollegeIdAndRoleAndAccountStatusAndIdNot(1L, Role.COLLEGE_ADMIN, AccountStatus.ACTIVE, 30L))
                .thenReturn(1L);
        AdminDeletionRequestResponse approved = service.approveDeletionRequest(77L, 1L, "Replaced", "127.0.0.1");
        assertThat(approved.status()).isEqualTo(AdminDeletionStatus.APPROVED);
        assertThat(admin.getAccountStatus()).isEqualTo(AccountStatus.DELETED);
        assertThat(admin.getEmail()).isEqualTo("deleted-user-30@deleted.looptask.local");
        verify(auditService).record(eq(1L), eq("SUPER_ADMIN"), eq(AuditAction.COLLEGE_ADMIN_DELETED),
                eq("USER"), eq(30L), eq(1L), eq("127.0.0.1"), any());
    }

    @Test
    void rejectionLeavesAdminSuspendedUntilExplicitSuperAdminRestoration() {
        User admin = new User("dean@glbitm.ac.in", "hash", Role.COLLEGE_ADMIN, 1L);
        ReflectionTestUtils.setField(admin, "id", 30L);
        ReflectionTestUtils.setField(admin, "accountStatus", AccountStatus.SUSPENDED);

        College college = new College("G.L. Bajaj", "GLBITM", "glbitm.ac.in", "Greater Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(college, "id", 1L);

        AdminDeletionRequest req = new AdminDeletionRequest(
                30L, 1L, "Dr. Dean", "dean@glbitm.ac.in", "Leave", Instant.now());
        ReflectionTestUtils.setField(req, "id", 88L);

        when(deletionRequestRepository.findById(88L)).thenReturn(Optional.of(req));
        when(userRepository.findById(30L)).thenReturn(Optional.of(admin));
        when(collegeRepository.findById(1L)).thenReturn(Optional.of(college));

        AdminDeletionRequestResponse rejected = service.rejectDeletionRequest(88L, 1L, "Keep admin role", "127.0.0.1");
        assertThat(rejected.status()).isEqualTo(AdminDeletionStatus.REJECTED);
        assertThat(admin.getAccountStatus()).isEqualTo(AccountStatus.SUSPENDED);

        AdminDeletionRequestResponse restored = service.restoreRejectedAdminAccess(88L, 1L, "Restored after call", "127.0.0.1");
        assertThat(restored.accountStatus()).isEqualTo("ACTIVE");
        assertThat(admin.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        verify(auditService).record(eq(1L), eq("SUPER_ADMIN"), eq(AuditAction.ADMIN_ACCESS_RESTORED),
                eq("USER"), eq(30L), eq(1L), eq("127.0.0.1"), any());
    }
}
