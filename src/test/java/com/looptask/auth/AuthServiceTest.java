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
import com.looptask.student.CollegeVerificationStatus;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import com.looptask.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private StudentProfileRepository studentProfileRepository;
    @Mock
    private VerificationTokenRepository verificationTokenRepository;
    @Mock
    private CollegeRepository collegeRepository;
    @Mock
    private CollegeVerificationService collegeVerificationService;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private AuditService auditService;
    @Mock
    private TransactionTemplate transactionTemplate;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
        authService = new AuthService(
                userRepository,
                studentProfileRepository,
                verificationTokenRepository,
                collegeRepository,
                collegeVerificationService,
                passwordEncoder,
                authenticationManager,
                auditService,
                transactionTemplate,
                5,
                15
        );

        lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<Object> callback = invocation.getArgument(0);
            return callback.doInTransaction(mock(TransactionStatus.class));
        });
        lenient().doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(mock(TransactionStatus.class));
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }

    @Test
    void registerStudentHashesPasswordActivatesAccountAndCreatesPendingCollegeVerification() {
        College glbitm = new College(
                "G.L. Bajaj Institute of Technology & Management", "GLBITM", "glbitm.ac.in",
                "Greater Noida", "Uttar Pradesh", CollegeStatus.ACTIVE
        );
        ReflectionTestUtils.setField(glbitm, "id", 1L);

        RegisterRequest request = new RegisterRequest(
                "Aarav Sharma",
                "Aarav@glbitm.ac.in",
                "StrongPass@123",
                1L
        );

        when(userRepository.existsByEmailIgnoreCase("aarav@glbitm.ac.in")).thenReturn(false);
        when(collegeRepository.findById(1L)).thenReturn(Optional.of(glbitm));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            ReflectionTestUtils.setField(u, "id", 1L);
            return u;
        });
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(i -> i.getArgument(0));

        AuthUserResponse response = authService.registerStudent(request);

        assertThat(response.email()).isEqualTo("aarav@glbitm.ac.in");
        assertThat(response.role()).isEqualTo(Role.STUDENT);
        assertThat(response.emailVerified()).isTrue();
        assertThat(response.accountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(response.collegeId()).isEqualTo(1L);
        assertThat(response.collegeVerificationStatus()).isEqualTo(CollegeVerificationStatus.PENDING);
        assertThat(response.otpEligible()).isFalse();
        assertThat(response.collegeName()).isEqualTo("G.L. Bajaj Institute of Technology & Management");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        String storedHash = userCaptor.getValue().getPasswordHash();
        assertThat(storedHash).startsWith("$argon2id$");
        assertThat(passwordEncoder.matches("StrongPass@123", storedHash)).isTrue();
        assertThat(userCaptor.getValue().getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);

        verify(verificationTokenRepository, never()).save(any());
        verify(collegeVerificationService).prepareManualPendingOnRegistration(any(User.class), eq(glbitm));
    }

    @Test
    void registerStudentRejectsDuplicateEmail() {
        RegisterRequest request = new RegisterRequest(
                "Aarav Sharma", "aarav@college.edu.in", "StrongPass@123", 1L
        );
        when(userRepository.existsByEmailIgnoreCase("aarav@college.edu.in")).thenReturn(true);

        assertThatThrownBy(() -> authService.registerStudent(request))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);

        verify(userRepository, never()).save(any());
    }

    @Test
    void registerStudentRejectsInactiveOrMissingCollege() {
        College suspended = new College("Old", "OLD", null, "Delhi", "Delhi", CollegeStatus.SUSPENDED);
        ReflectionTestUtils.setField(suspended, "id", 9L);
        RegisterRequest request = new RegisterRequest(
                "Aarav Sharma", "aarav@gmail.com", "StrongPass@123", 9L
        );
        when(userRepository.existsByEmailIgnoreCase("aarav@gmail.com")).thenReturn(false);
        when(collegeRepository.findById(9L)).thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> authService.registerStudent(request))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void authenticateActivatesLegacyPendingEmailAccountOnLogin() {
        User user = new User("aarav@college.edu.in", "$argon2id$hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", 11L);
        College college = new College("College", "COL", null, "Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(college, "id", 1L);
        StudentProfile profile = new StudentProfile(user, "Aarav Sharma", "College");

        when(userRepository.findByEmailIgnoreCase("aarav@college.edu.in")).thenReturn(Optional.of(user));
        when(userRepository.findById(11L)).thenReturn(Optional.of(user));
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken("aarav@college.edu.in", null));
        when(studentProfileRepository.findById(11L)).thenReturn(Optional.of(profile));
        when(collegeRepository.findById(1L)).thenReturn(Optional.of(college));

        AuthService.LoginResult result = authService.authenticate(new LoginRequest("aarav@college.edu.in", "StrongPass@123"));

        assertThat(result.user().accountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(result.user().emailVerified()).isTrue();
        assertThat(user.getAccountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(user.getLastLoginAt()).isNotNull();
    }

    @Test
    void authenticateBlocksSuspendedUserAfterPasswordCheck() {
        User user = new User("suspended@college.edu.in", "$argon2id$hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "accountStatus", AccountStatus.SUSPENDED);

        when(userRepository.findByEmailIgnoreCase("suspended@college.edu.in")).thenReturn(Optional.of(user));
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken("suspended@college.edu.in", null));

        assertThatThrownBy(() -> authService.authenticate(new LoginRequest("suspended@college.edu.in", "StrongPass@123")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("suspended")
                .extracting("status")
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void authenticateIncrementsFailedAttemptsOnWrongPasswordAndLocksAccount() {
        User user = new User("aarav@college.edu.in", "$argon2id$hash", Role.STUDENT, null);
        ReflectionTestUtils.setField(user, "failedLoginAttempts", 4);

        when(userRepository.findByEmailIgnoreCase("aarav@college.edu.in")).thenReturn(Optional.of(user));
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.authenticate(new LoginRequest("aarav@college.edu.in", "WrongPass1!")))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(user.getFailedLoginAttempts()).isEqualTo(5);
        assertThat(user.getLockedUntil()).isNotNull();
    }

    @Test
    void changePasswordUpdatesHashWhenCurrentPasswordMatches() {
        User user = new User("aarav@college.edu.in", passwordEncoder.encode("StrongPass@123"), Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", 12L);
        user.markEmailVerified();

        when(userRepository.findById(12L)).thenReturn(Optional.of(user));

        authService.changePassword(12L, new ChangePasswordRequest("StrongPass@123", "UpdatedPass@456"));

        assertThat(passwordEncoder.matches("UpdatedPass@456", user.getPasswordHash())).isTrue();
        verify(userRepository).save(user);
    }

    @Test
    void changePasswordRejectsIncorrectCurrentPasswordAndIdenticalNewPassword() {
        User user = new User("aarav@college.edu.in", passwordEncoder.encode("StrongPass@123"), Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", 12L);
        user.markEmailVerified();

        when(userRepository.findById(12L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.changePassword(
                12L, new ChangePasswordRequest("WrongPass@999", "UpdatedPass@456")))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThatThrownBy(() -> authService.changePassword(
                12L, new ChangePasswordRequest("StrongPass@123", "StrongPass@123")))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(userRepository, never()).save(any());
    }

    @Test
    void changePasswordAllowsLoginWithNewPasswordAndRejectsPreviousPassword() {
        User user = new User("aarav@college.edu.in", passwordEncoder.encode("StrongPass@123"), Role.STUDENT, 1L);
        ReflectionTestUtils.setField(user, "id", 12L);
        user.markEmailVerified();
        College college = new College("College", "COL", null, "Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(college, "id", 1L);
        StudentProfile profile = new StudentProfile(user, "Aarav Sharma", "College");

        when(userRepository.findById(12L)).thenReturn(Optional.of(user));
        when(userRepository.findByEmailIgnoreCase("aarav@college.edu.in")).thenReturn(Optional.of(user));
        when(studentProfileRepository.findById(12L)).thenReturn(Optional.of(profile));
        when(collegeRepository.findById(1L)).thenReturn(Optional.of(college));
        when(authenticationManager.authenticate(any())).thenAnswer(inv -> {
            UsernamePasswordAuthenticationToken token = inv.getArgument(0);
            String raw = String.valueOf(token.getCredentials());
            if (!passwordEncoder.matches(raw, user.getPasswordHash())) {
                throw new BadCredentialsException("Invalid credentials");
            }
            return new UsernamePasswordAuthenticationToken(token.getPrincipal(), null);
        });

        authService.changePassword(12L, new ChangePasswordRequest("StrongPass@123", "UpdatedPass@456"));

        assertThatThrownBy(() -> authService.authenticate(new LoginRequest("aarav@college.edu.in", "StrongPass@123")))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        AuthService.LoginResult loginSuccess = authService.authenticate(
                new LoginRequest("aarav@college.edu.in", "UpdatedPass@456")
        );
        assertThat(loginSuccess.user().email()).isEqualTo("aarav@college.edu.in");
        assertThat(loginSuccess.user().accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    @Test
    void deletedUserCannotLogIn() {
        User deleted = new User("deleted-user-9@deleted.looptask.local", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(deleted, "accountStatus", AccountStatus.DELETED);

        when(userRepository.findByEmailIgnoreCase("deleted-user-9@deleted.looptask.local"))
                .thenReturn(Optional.of(deleted));
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken("deleted-user-9@deleted.looptask.local", null));

        assertThatThrownBy(() -> authService.authenticate(
                new LoginRequest("deleted-user-9@deleted.looptask.local", "StrongPass@123")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("deleted")
                .extracting("status")
                .isEqualTo(HttpStatus.FORBIDDEN);
    }
}

