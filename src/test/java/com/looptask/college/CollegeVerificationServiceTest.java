package com.looptask.college;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.college.dto.StudentVerificationItem;
import com.looptask.common.exception.BusinessException;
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
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.ReentrantLock;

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
class CollegeVerificationServiceTest {

    @Mock
    private CollegeRepository collegeRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private StudentProfileRepository studentProfileRepository;
    @Mock
    private CollegeVerificationHistoryRepository historyRepository;
    @Mock
    private AuditService auditService;
    @Mock
    private TransactionTemplate transactionTemplate;

    private CollegeVerificationService service;

    @BeforeEach
    void setUp() {
        service = new CollegeVerificationService(
                collegeRepository,
                userRepository,
                studentProfileRepository,
                historyRepository,
                auditService,
                transactionTemplate
        );

        lenient().when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<Object> callback = invocation.getArgument(0);
            return callback.doInTransaction(mock(TransactionStatus.class));
        });
    }

    @Test
    void prepareManualPendingOnRegistrationRecordsPendingHistory() {
        College glbitm = activeGlbitm();
        User glbStudent = studentUser(1L, "rahul@glbitm.ac.in", 1L);

        service.prepareManualPendingOnRegistration(glbStudent, glbitm);

        ArgumentCaptor<CollegeVerificationHistory> captor = ArgumentCaptor.forClass(CollegeVerificationHistory.class);
        verify(historyRepository).save(captor.capture());
        assertThat(captor.getValue().getStudentUserId()).isEqualTo(1L);
        assertThat(captor.getValue().getCollegeId()).isEqualTo(1L);
        assertThat(captor.getValue().getAction()).isEqualTo(CollegeVerificationAction.REQUESTED);
    }

    @Test
    void verifiedStudentCannotRequestAnotherCollege() {
        User student = studentUser(1L, "rahul@glbitm.ac.in", 1L);
        StudentProfile profile = new StudentProfile(student, "Rahul", "G.L. Bajaj");
        ReflectionTestUtils.setField(profile, "userId", 1L);
        profile.updateCollegeVerification(CollegeVerificationStatus.VERIFIED, 99L, "Verified", Instant.now());

        when(studentProfileRepository.findWithUserByUserIdForUpdate(1L)).thenReturn(Optional.of(profile));

        assertThatThrownBy(() -> service.requestCollegeVerification(1L, 2L, "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
        verify(userRepository, never()).save(any());
    }

    @Test
    void pendingStudentCannotCreateDuplicatePendingRequestForDifferentCollege() {
        User student = studentUser(1L, "rahul@gmail.com", 1L);
        StudentProfile profile = new StudentProfile(student, "Rahul", "G.L. Bajaj");
        ReflectionTestUtils.setField(profile, "userId", 1L);

        when(studentProfileRepository.findWithUserByUserIdForUpdate(1L)).thenReturn(Optional.of(profile));

        assertThatThrownBy(() -> service.requestCollegeVerification(1L, 2L, "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
        verify(userRepository, never()).save(any());
    }

    @Test
    void rejectedStudentCannotRequestDifferentCollegeUntilRevoked() {
        User student = studentUser(1L, "rahul@gmail.com", 1L);
        StudentProfile profile = new StudentProfile(student, "Rahul", "G.L. Bajaj");
        ReflectionTestUtils.setField(profile, "userId", 1L);
        profile.updateCollegeVerification(CollegeVerificationStatus.REJECTED, 99L, "Invalid ID", Instant.now());

        when(studentProfileRepository.findWithUserByUserIdForUpdate(1L)).thenReturn(Optional.of(profile));

        assertThatThrownBy(() -> service.requestCollegeVerification(1L, 2L, "127.0.0.1"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("revoked")
                .extracting("status")
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void revokedStudentCanRequestNewCollegeAndOnlyNewCollegeRemainsActiveAfterVerification() {
        College otherCollege = new College("Other Institute", "OTHER", "other.edu", "Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(otherCollege, "id", 2L);

        User student = studentUser(1L, "rahul@gmail.com", null);
        StudentProfile profile = new StudentProfile(student, "Rahul", "G.L. Bajaj");
        ReflectionTestUtils.setField(profile, "userId", 1L);
        profile.revokeCollegeVerification(1L, 99L, "Left college", Instant.now().minusSeconds(60));

        when(studentProfileRepository.findWithUserByUserIdForUpdate(1L)).thenReturn(Optional.of(profile));
        when(collegeRepository.findById(2L)).thenReturn(Optional.of(otherCollege));
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(i -> i.getArgument(0));

        StudentVerificationItem updated = service.requestCollegeVerification(1L, 2L, "127.0.0.1");

        assertThat(student.getCollegeId()).isEqualTo(2L);
        assertThat(updated.collegeId()).isEqualTo(2L);
        assertThat(updated.collegeVerificationStatus()).isEqualTo(CollegeVerificationStatus.PENDING);

        ArgumentCaptor<CollegeVerificationHistory> historyCaptor = ArgumentCaptor.forClass(CollegeVerificationHistory.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getAction()).isEqualTo(CollegeVerificationAction.REQUESTED);
        assertThat(historyCaptor.getValue().getCollegeId()).isEqualTo(2L);

        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(transactionTemplate, auditService);
        inOrder.verify(transactionTemplate).execute(any());
        inOrder.verify(auditService).record(
                eq(1L), eq("STUDENT"), eq(AuditAction.STUDENT_REASSIGNMENT_REQUESTED),
                eq("STUDENT"), eq(1L), eq(2L), eq("127.0.0.1"), any()
        );
    }

    @Test
    void simultaneousCollegeRequestsAllowOnlyOneUnderRowLock() throws Exception {
        College collegeTwo = new College("College Two", "C2", null, "Noida", "UP", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(collegeTwo, "id", 2L);
        College collegeThree = new College("College Three", "C3", null, "Delhi", "DL", CollegeStatus.ACTIVE);
        ReflectionTestUtils.setField(collegeThree, "id", 3L);

        User student = studentUser(1L, "rahul@gmail.com", null);
        StudentProfile profile = new StudentProfile(student, "Rahul", "G.L. Bajaj");
        ReflectionTestUtils.setField(profile, "userId", 1L);
        profile.revokeCollegeVerification(1L, 99L, "Left college", Instant.now().minusSeconds(60));

        ReentrantLock rowLock = new ReentrantLock();
        when(studentProfileRepository.findWithUserByUserIdForUpdate(1L)).thenAnswer(inv -> {
            rowLock.lock();
            return Optional.of(profile);
        });
        lenient().when(collegeRepository.findById(2L)).thenReturn(Optional.of(collegeTwo));
        lenient().when(collegeRepository.findById(3L)).thenReturn(Optional.of(collegeThree));
        when(studentProfileRepository.save(any(StudentProfile.class))).thenAnswer(i -> i.getArgument(0));

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> taskForTwo = () -> {
                startGate.await();
                try {
                    service.requestCollegeVerification(1L, 2L, "127.0.0.1");
                    return true;
                } catch (BusinessException ex) {
                    return false;
                } finally {
                    if (rowLock.isHeldByCurrentThread()) {
                        rowLock.unlock();
                    }
                }
            };
            Callable<Boolean> taskForThree = () -> {
                startGate.await();
                try {
                    service.requestCollegeVerification(1L, 3L, "127.0.0.1");
                    return true;
                } catch (BusinessException ex) {
                    return false;
                } finally {
                    if (rowLock.isHeldByCurrentThread()) {
                        rowLock.unlock();
                    }
                }
            };

            Future<Boolean> f1 = pool.submit(taskForTwo);
            Future<Boolean> f2 = pool.submit(taskForThree);
            startGate.countDown();

            List<Boolean> outcomes = List.of(f1.get(), f2.get());
            assertThat(outcomes.stream().filter(Boolean::booleanValue).count()).isEqualTo(1L);
            assertThat(student.getCollegeId()).isIn(2L, 3L);
            assertThat(profile.getCollegeVerificationStatus()).isEqualTo(CollegeVerificationStatus.PENDING);
        } finally {
            pool.shutdownNow();
        }
    }

    private College activeGlbitm() {
        College glbitm = new College(
                "G.L. Bajaj Institute of Technology & Management", "GLBITM", "glbitm.ac.in",
                "Greater Noida", "Uttar Pradesh", CollegeStatus.ACTIVE
        );
        ReflectionTestUtils.setField(glbitm, "id", 1L);
        return glbitm;
    }

    private User studentUser(Long id, String email, Long collegeId) {
        User u = new User(email, "hash", Role.STUDENT, collegeId);
        ReflectionTestUtils.setField(u, "id", id);
        u.markEmailVerified();
        return u;
    }
}
