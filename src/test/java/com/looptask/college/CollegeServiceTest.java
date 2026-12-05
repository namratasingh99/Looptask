package com.looptask.college;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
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
import com.looptask.common.exception.BusinessException;
import com.looptask.notification.NotificationService;
import com.looptask.security.CustomUserDetails;
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.student.VerificationMethod;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CollegeServiceTest {

    @Mock
    private CollegeRepository collegeRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private StudentProfileRepository studentProfileRepository;
    @Mock
    private VerificationTokenRepository verificationTokenRepository;
    @Mock
    private CollegeEmailOtpRepository otpRepository;
    @Mock
    private CollegeVerificationHistoryRepository historyRepository;
    @Mock
    private AuditService auditService;

    @Mock
    private NotificationService notificationService;

    private CollegeService collegeService;

    @BeforeEach
    void setUp() {
        collegeService = new CollegeService(
                collegeRepository,
                userRepository,
                studentProfileRepository,
                verificationTokenRepository,
                otpRepository,
                historyRepository,
                auditService,
                notificationService,
                "http://localhost:8080",
                48
        );
    }

    @Test
    void createCollegeSavesUppercaseCodeAndAudits() {
        User superAdmin = new User("owner@looptask.in", "hash", Role.SUPER_ADMIN, null);
        ReflectionTestUtils.setField(superAdmin, "id", 1L);
        CustomUserDetails actor = new CustomUserDetails(superAdmin);

        when(collegeRepository.existsByNameIgnoreCase("NIT Karnataka")).thenReturn(false);
        when(collegeRepository.existsByCodeIgnoreCase("NITK")).thenReturn(false);
        when(collegeRepository.save(any(College.class))).thenAnswer(invocation -> {
            College c = invocation.getArgument(0);
            ReflectionTestUtils.setField(c, "id", 10L);
            return c;
        });

        CollegeResponse created = collegeService.createCollege(
                new CreateCollegeRequest("NIT Karnataka", "nitk", "nitk.edu.in", "Surathkal", "Karnataka", null),
                actor,
                "127.0.0.1"
        );

        assertThat(created.id()).isEqualTo(10L);
        assertThat(created.code()).isEqualTo("NITK");
        assertThat(created.status()).isEqualTo(CollegeStatus.ACTIVE);
        verify(auditService).record(
                eq(1L), eq("SUPER_ADMIN"), eq(AuditAction.COLLEGE_CREATED),
                eq("COLLEGE"), eq(10L), eq(10L), eq("127.0.0.1"), any()
        );
    }

    @Test
    void inviteCollegeAdminRequiresActiveCollegeAndReturnsInviteUrl() {
        User superAdmin = new User("owner@looptask.in", "hash", Role.SUPER_ADMIN, null);
        ReflectionTestUtils.setField(superAdmin, "id", 1L);
        CustomUserDetails actor = new CustomUserDetails(superAdmin);

        College active = new College("NIT Karnataka", "NITK", "nitk.edu.in", "Surathkal", "Karnataka", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(active, "id", 10L);

        when(collegeRepository.findById(10L)).thenReturn(Optional.of(active));
        when(userRepository.existsByEmailIgnoreCase("dean@nitk.edu.in")).thenReturn(false);

        CollegeAdminInviteResponse response = collegeService.inviteCollegeAdmin(
                new InviteCollegeAdminRequest("Dr. Rao", "dean@nitk.edu.in", 10L),
                actor,
                "127.0.0.1"
        );

        assertThat(response.invitedEmail()).isEqualTo("dean@nitk.edu.in");
        assertThat(response.collegeName()).isEqualTo("NIT Karnataka");
        assertThat(response.inviteUrl()).startsWith("http://localhost:8080/pages/accept-invite.html?token=");
        assertThat(response.expiresAt()).isNotNull();

        ArgumentCaptor<VerificationToken> captor = ArgumentCaptor.forClass(VerificationToken.class);
        verify(verificationTokenRepository).save(captor.capture());
        assertThat(captor.getValue().getTokenType()).isEqualTo(TokenType.COLLEGE_ADMIN_INVITE);
        assertThat(captor.getValue().getTargetCollegeId()).isEqualTo(10L);
        assertThat(captor.getValue().getTokenHash()).hasSize(64);
    }

    @Test
    void collegeAdminCannotVerifyStudentFromAnotherCollege() {
        User collegeAdminUser = new User("admin@college1.edu", "hash", Role.COLLEGE_ADMIN, 1L);
        ReflectionTestUtils.setField(collegeAdminUser, "id", 20L);
        CustomUserDetails collegeAdmin = new CustomUserDetails(collegeAdminUser);

        User otherCollegeStudent = new User("student@college2.edu", "hash", Role.STUDENT, 2L);
        ReflectionTestUtils.setField(otherCollegeStudent, "id", 50L);
        StudentProfile profile = new StudentProfile(otherCollegeStudent, "Riya", "College Two");
        ReflectionTestUtils.setField(profile, "userId", 50L);

        when(studentProfileRepository.findWithUserByUserIdForUpdate(50L)).thenReturn(Optional.of(profile));

        assertThatThrownBy(() -> collegeService.decideStudentVerification(
                collegeAdmin, 50L, CollegeVerificationStatus.VERIFIED, "Looks good", "127.0.0.1"
        ))
                .isInstanceOf(AccessDeniedException.class);

        verify(studentProfileRepository, never()).save(any());
        verify(auditService).record(
                eq(20L), eq("COLLEGE_ADMIN"), eq(AuditAction.CROSS_COLLEGE_ACCESS_DENIED),
                eq("STUDENT"), eq(50L), eq(1L), eq("127.0.0.1"), any()
        );
    }

    @Test
    void collegeAdminCanManuallyVerifyStudentInSameCollege() {
        User collegeAdminUser = new User("admin@college1.edu", "hash", Role.COLLEGE_ADMIN, 1L);
        ReflectionTestUtils.setField(collegeAdminUser, "id", 20L);
        CustomUserDetails collegeAdmin = new CustomUserDetails(collegeAdminUser);

        User sameCollegeStudent = new User("student@gmail.com", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(sameCollegeStudent, "id", 51L);
        StudentProfile profile = new StudentProfile(sameCollegeStudent, "Kiran", "College One");
        ReflectionTestUtils.setField(profile, "userId", 51L);

        when(studentProfileRepository.findWithUserByUserIdForUpdate(51L)).thenReturn(Optional.of(profile));
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(i -> i.getArgument(0));

        StudentVerificationItem updated = collegeService.decideStudentVerification(
                collegeAdmin, 51L, CollegeVerificationStatus.VERIFIED, "Verified ID card", "127.0.0.1"
        );

        assertThat(updated.collegeVerificationStatus()).isEqualTo(CollegeVerificationStatus.VERIFIED);
        assertThat(updated.verificationMethod()).isEqualTo(VerificationMethod.MANUAL_ADMIN);
        assertThat(profile.getVerifiedBy()).isEqualTo(20L);
        verify(historyRepository).save(any(CollegeVerificationHistory.class));
        verify(auditService).record(
                eq(20L), eq("COLLEGE_ADMIN"), eq(AuditAction.STUDENT_COLLEGE_VERIFIED),
                eq("STUDENT"), eq(51L), eq(1L), eq("127.0.0.1"), any()
        );
    }

    @Test
    void revokeStudentPreservesUserAccountClearsCollegeAssociationAndAudits() {
        User collegeAdminUser = new User("admin@college1.edu", "hash", Role.COLLEGE_ADMIN, 1L);
        ReflectionTestUtils.setField(collegeAdminUser, "id", 20L);
        CustomUserDetails collegeAdmin = new CustomUserDetails(collegeAdminUser);

        User student = new User("student@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(student, "id", 55L);
        StudentProfile profile = new StudentProfile(student, "Meera", "G.L. Bajaj");
        ReflectionTestUtils.setField(profile, "userId", 55L);
        profile.markAutoVerifiedByOtp(Instant.now().minusSeconds(60));

        when(studentProfileRepository.findWithUserByUserIdForUpdate(55L)).thenReturn(Optional.of(profile));
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(i -> i.getArgument(0));

        StudentVerificationItem revoked = collegeService.revokeStudent(
                collegeAdmin, 55L, "Graduated / left college", "127.0.0.1"
        );

        assertThat(student.getCollegeId()).isNull();
        assertThat(revoked.collegeVerificationStatus()).isEqualTo(CollegeVerificationStatus.REVOKED);
        assertThat(revoked.verificationMethod()).isNull();
        assertThat(revoked.revocationReason()).isEqualTo("Graduated / left college");
        verify(userRepository, never()).delete(any());
        verify(historyRepository).save(any(CollegeVerificationHistory.class));
        verify(auditService).record(
                eq(20L), eq("COLLEGE_ADMIN"), eq(AuditAction.STUDENT_COLLEGE_REVOKED),
                eq("STUDENT"), eq(55L), eq(1L), eq("127.0.0.1"), any()
        );
    }

    @Test
    void collegeAdminCannotViewHistoryOfUnrelatedCollegeStudent() {
        User collegeAdminUser = new User("admin@college1.edu", "hash", Role.COLLEGE_ADMIN, 1L);
        ReflectionTestUtils.setField(collegeAdminUser, "id", 20L);
        CustomUserDetails collegeAdmin = new CustomUserDetails(collegeAdminUser);

        User otherStudent = new User("other@college2.edu", "hash", Role.STUDENT, 2L);
        ReflectionTestUtils.setField(otherStudent, "id", 60L);
        StudentProfile profile = new StudentProfile(otherStudent, "Dev", "College Two");
        ReflectionTestUtils.setField(profile, "userId", 60L);

        when(studentProfileRepository.findWithUserByUserId(60L)).thenReturn(Optional.of(profile));
        when(historyRepository.existsByStudentUserIdAndCollegeId(60L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> collegeService.getStudentVerificationHistoryForCollege(collegeAdmin, 60L, "127.0.0.1"))
                .isInstanceOf(AccessDeniedException.class);
        verify(auditService).record(
                eq(20L), eq("COLLEGE_ADMIN"), eq(AuditAction.CROSS_COLLEGE_ACCESS_DENIED),
                eq("STUDENT"), eq(60L), eq(1L), eq("127.0.0.1"), any()
        );
    }

    @Test
    void collegeAdminCanViewHistoryForStudentWithCollegeHistory() {
        User collegeAdminUser = new User("admin@college1.edu", "hash", Role.COLLEGE_ADMIN, 1L);
        ReflectionTestUtils.setField(collegeAdminUser, "id", 20L);
        CustomUserDetails collegeAdmin = new CustomUserDetails(collegeAdminUser);

        User revokedStudent = new User("student@glbitm.ac.in", "hash", Role.STUDENT, null);
        ReflectionTestUtils.setField(revokedStudent, "id", 55L);
        StudentProfile profile = new StudentProfile(revokedStudent, "Meera", "G.L. Bajaj");
        ReflectionTestUtils.setField(profile, "userId", 55L);

        CollegeVerificationHistory entry = new CollegeVerificationHistory(
                55L, 1L, CollegeVerificationAction.REVOKED, null, 20L, "Left college"
        );
        when(studentProfileRepository.findWithUserByUserId(55L)).thenReturn(Optional.of(profile));
        when(historyRepository.existsByStudentUserIdAndCollegeId(55L, 1L)).thenReturn(true);
        when(historyRepository.findByStudentUserIdAndCollegeIdOrderByCreatedAtDesc(55L, 1L))
                .thenReturn(List.of(entry));

        List<VerificationHistoryItem> items = collegeService.getStudentVerificationHistoryForCollege(
                collegeAdmin, 55L, "127.0.0.1"
        );
        assertThat(items).hasSize(1);
        assertThat(items.getFirst().action()).isEqualTo(CollegeVerificationAction.REVOKED);
    }

    @Test
    void updateCollegeEmailDomainAndComputeStatistics() {
        User superAdmin = new User("owner@looptask.in", "hash", Role.SUPER_ADMIN, null);
        ReflectionTestUtils.setField(superAdmin, "id", 1L);
        CustomUserDetails actor = new CustomUserDetails(superAdmin);

        College glbitm = new College(
                "G.L. Bajaj Institute of Technology & Management", "GLBITM", null,
                "Greater Noida", "Uttar Pradesh", CollegeStatus.ACTIVE
        );
        ReflectionTestUtils.setField(glbitm, "id", 1L);

        when(collegeRepository.findById(1L)).thenReturn(Optional.of(glbitm));
        when(collegeRepository.save(any(College.class))).thenAnswer(i -> i.getArgument(0));

        CollegeResponse updated = collegeService.updateCollegeEmailDomain(1L, " @GLBITM.AC.IN ", actor, "127.0.0.1");
        assertThat(updated.emailDomain()).isEqualTo("glbitm.ac.in");

        when(collegeRepository.findAll(any(Sort.class))).thenReturn(List.of(glbitm));
        when(studentProfileRepository.countByUserCollegeId(1L)).thenReturn(12L);
        when(studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatusAndVerificationMethod(
                1L, CollegeVerificationStatus.VERIFIED, VerificationMethod.EMAIL_OTP)).thenReturn(7L);
        when(studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatusAndVerificationMethod(
                1L, CollegeVerificationStatus.VERIFIED, VerificationMethod.MANUAL_ADMIN)).thenReturn(3L);
        when(studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatus(
                1L, CollegeVerificationStatus.PENDING)).thenReturn(1L);
        when(studentProfileRepository.countByUserCollegeIdAndCollegeVerificationStatus(
                1L, CollegeVerificationStatus.REJECTED)).thenReturn(1L);
        when(studentProfileRepository.countRevokedStudentsByCollegeId(1L)).thenReturn(2L);

        List<CollegeStatsResponse> stats = collegeService.listCollegeStatistics();
        assertThat(stats).hasSize(1);
        assertThat(stats.getFirst().autoVerifiedCount()).isEqualTo(7L);
        assertThat(stats.getFirst().manualVerifiedCount()).isEqualTo(3L);
        assertThat(stats.getFirst().pendingCount()).isEqualTo(1L);
        assertThat(stats.getFirst().rejectedCount()).isEqualTo(1L);
        assertThat(stats.getFirst().revokedCount()).isEqualTo(2L);
    }

    @Test
    void inviteCollegeAdminRejectsSuspendedCollege() {
        User superAdmin = new User("owner@looptask.in", "hash", Role.SUPER_ADMIN, null);
        ReflectionTestUtils.setField(superAdmin, "id", 1L);
        CustomUserDetails actor = new CustomUserDetails(superAdmin);

        College suspended = new College("Old College", "OLD", null, "Pune", "MH", CollegeStatus.SUSPENDED);
        ReflectionTestUtils.setField(suspended, "id", 11L);
        when(collegeRepository.findById(11L)).thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> collegeService.inviteCollegeAdmin(
                new InviteCollegeAdminRequest("Dr. X", "x@old.edu", 11L), actor, "127.0.0.1"
        ))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void assignStudentToCollegeRejectsStudentAlreadyAssociatedWithACollege() {
        User superAdmin = new User("owner@looptask.in", "hash", Role.SUPER_ADMIN, null);
        ReflectionTestUtils.setField(superAdmin, "id", 1L);
        CustomUserDetails actor = new CustomUserDetails(superAdmin);

        College collegeTwo = new College("College Two", "C2", null, "Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(collegeTwo, "id", 2L);

        User studentWithCollege = new User("student@college1.edu", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(studentWithCollege, "id", 70L);
        StudentProfile profile = new StudentProfile(studentWithCollege, "Ananya", "College One");
        ReflectionTestUtils.setField(profile, "userId", 70L);

        when(collegeRepository.findById(2L)).thenReturn(Optional.of(collegeTwo));
        when(studentProfileRepository.findWithUserByUserIdForUpdate(70L)).thenReturn(Optional.of(profile));

        assertThatThrownBy(() -> collegeService.assignStudentToCollege(2L, 70L, actor, "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
        verify(userRepository, never()).save(any());
    }
}
