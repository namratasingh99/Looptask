package com.looptask.payment;

import com.looptask.audit.AuditService;
import com.looptask.common.exception.BusinessException;
import com.looptask.notification.NotificationService;
import com.looptask.payment.dto.ConfirmNoteRequest;
import com.looptask.payment.dto.ConfirmPaymentRequest;
import com.looptask.payment.dto.DisputePaymentRequest;
import com.looptask.payment.dto.PaymentRecordResponse;
import com.looptask.project.Project;
import com.looptask.project.ProjectRepository;
import com.looptask.project.ProjectStatus;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.user.AccountStatus;
import com.looptask.user.Role;
import com.looptask.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRecordRepository paymentRecordRepository;

    @Mock
    private PaymentMilestoneRepository milestoneRepository;

    @Mock
    private PaymentHistoryRepository historyRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private StudentProfileRepository studentProfileRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private AuditService auditService;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService(
                paymentRecordRepository,
                milestoneRepository,
                historyRepository,
                projectRepository,
                studentProfileRepository,
                new CollegeVerificationGuard(studentProfileRepository),
                notificationService,
                auditService
        );
    }

    private StudentProfile verified(Long userId, String name) {
        User u = new User("u" + userId + "@glbitm.ac.in", "hash", Role.STUDENT, 1L);
        ReflectionTestUtils.setField(u, "id", userId);
        ReflectionTestUtils.setField(u, "accountStatus", AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(u, "emailVerified", true);
        StudentProfile p = new StudentProfile(u, name, "GLBITM");
        ReflectionTestUtils.setField(p, "userId", userId);
        p.markAutoVerifiedByOtp(Instant.now());
        return p;
    }

    @Test
    void getOrInitializeProjectPaymentCreatesRecordLinkedToProjectTaskPayerAndPayee() {
        StudentProfile creator = verified(10L, "Creator A");
        StudentProfile freelancer = verified(20L, "Freelancer B");
        Project completedProject = new Project(
                42L, 9L, 10L, 20L, 1L, "Build a Responsive Landing Page", new BigDecimal("500.00"), null, Instant.now()
        );
        ReflectionTestUtils.setField(completedProject, "id", 5L);
        ReflectionTestUtils.setField(completedProject, "status", ProjectStatus.COMPLETED);

        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(completedProject));
        when(paymentRecordRepository.findByProjectIdForUpdate(5L)).thenReturn(Optional.empty());
        when(paymentRecordRepository.save(any(PaymentRecord.class))).thenAnswer(inv -> {
            PaymentRecord pr = inv.getArgument(0);
            ReflectionTestUtils.setField(pr, "id", 77L);
            return pr;
        });
        when(studentProfileRepository.findAllById(any())).thenReturn(List.of(creator, freelancer));
        when(milestoneRepository.findByPaymentRecordIdOrderByIdAsc(77L)).thenReturn(List.of());
        when(historyRepository.findByPaymentRecordIdOrderByCreatedAtDesc(77L)).thenReturn(List.of());

        PaymentRecordResponse response = paymentService.getOrInitializeProjectPayment(5L, 10L);

        assertEquals(5L, response.projectId());
        assertEquals(42L, response.taskId());
        assertEquals(10L, response.payerUserId());
        assertEquals("Creator A", response.payerName());
        assertEquals(20L, response.payeeUserId());
        assertEquals("Freelancer B", response.payeeName());
        assertEquals(new BigDecimal("500.00"), response.agreedAmount());
        assertEquals(BigDecimal.ZERO, response.paidAmount());
        assertEquals(PaymentStatus.UNPAID, response.status());
        assertFalse(response.payerConfirmed());
        assertFalse(response.payeeConfirmed());

        ArgumentCaptor<PaymentHistory> histCaptor = ArgumentCaptor.forClass(PaymentHistory.class);
        verify(historyRepository).save(histCaptor.capture());
        assertEquals("RECORD_INITIALIZED", histCaptor.getValue().getAction());
    }

    @Test
    void singlePartyConfirmationDoesNotMarkConfirmedByBothUntilPayeeAlsoConfirms() {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(1L, 2L, 10L, 20L, 1L, "Mobile UI", new BigDecimal("2000.00"), null, Instant.now());
        ReflectionTestUtils.setField(project, "id", 5L);
        PaymentRecord record = new PaymentRecord(5L, 10L, 20L, new BigDecimal("2000.00"));
        ReflectionTestUtils.setField(record, "id", 88L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(freelancer));
        when(studentProfileRepository.findAllById(any())).thenReturn(List.of(creator, freelancer));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));
        when(paymentRecordRepository.findByProjectIdForUpdate(5L)).thenReturn(Optional.of(record));
        when(paymentRecordRepository.save(any(PaymentRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        when(milestoneRepository.findByPaymentRecordIdOrderByIdAsc(88L)).thenReturn(List.of());
        when(historyRepository.findByPaymentRecordIdOrderByCreatedAtDesc(88L)).thenReturn(List.of());

        BusinessException earlyConfirm = assertThrows(BusinessException.class,
                () -> paymentService.payeeConfirmReceipt(5L, 20L, null, "127.0.0.1"));
        assertEquals(HttpStatus.CONFLICT, earlyConfirm.getStatus());

        PaymentRecordResponse afterPayer = paymentService.payerMarkPaid(
                5L, 10L,
                new ConfirmPaymentRequest(new BigDecimal("2000.00"), PaymentMethod.UPI, "UTR987654321", "Paid via UPI"),
                "127.0.0.1"
        );
        assertEquals(PaymentStatus.MARKED_PAID_BY_CREATOR, afterPayer.status());
        assertTrue(afterPayer.payerConfirmed());
        assertNotNull(afterPayer.payerConfirmedAt());
        assertFalse(afterPayer.payeeConfirmed());

        PaymentRecordResponse afterPayee = paymentService.payeeConfirmReceipt(
                5L, 20L, new ConfirmNoteRequest(null, "Received in bank account"), "127.0.0.1"
        );
        assertEquals(PaymentStatus.CONFIRMED_BY_BOTH, afterPayee.status());
        assertTrue(afterPayee.payerConfirmed());
        assertTrue(afterPayee.payeeConfirmed());
        assertNotNull(afterPayee.payeeConfirmedAt());

        ArgumentCaptor<PaymentHistory> historyCaptor = ArgumentCaptor.forClass(PaymentHistory.class);
        verify(historyRepository, atLeastOnce()).save(historyCaptor.capture());
        List<String> actions = historyCaptor.getAllValues().stream().map(PaymentHistory::getAction).toList();
        assertTrue(actions.contains("PAYER_MARKED_PAID"));
        assertTrue(actions.contains("PAYEE_CONFIRMED_RECEIPT"));
    }

    @Test
    void duplicateConfirmationsAreRejectedWithConflict() {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(1L, 2L, 10L, 20L, 1L, "Landing Page", new BigDecimal("500.00"), null, Instant.now());
        ReflectionTestUtils.setField(project, "id", 5L);
        PaymentRecord record = new PaymentRecord(5L, 10L, 20L, new BigDecimal("500.00"));
        ReflectionTestUtils.setField(record, "id", 88L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(freelancer));
        when(studentProfileRepository.findAllById(any())).thenReturn(List.of(creator, freelancer));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));
        when(paymentRecordRepository.findByProjectIdForUpdate(5L)).thenReturn(Optional.of(record));
        when(paymentRecordRepository.save(any(PaymentRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        when(milestoneRepository.findByPaymentRecordIdOrderByIdAsc(88L)).thenReturn(List.of());
        when(historyRepository.findByPaymentRecordIdOrderByCreatedAtDesc(88L)).thenReturn(List.of());

        paymentService.payerMarkPaid(
                5L, 10L,
                new ConfirmPaymentRequest(new BigDecimal("500.00"), PaymentMethod.UPI, "UTR1", null),
                "127.0.0.1"
        );

        BusinessException dupPayer = assertThrows(BusinessException.class, () -> paymentService.payerMarkPaid(
                5L, 10L,
                new ConfirmPaymentRequest(new BigDecimal("500.00"), PaymentMethod.UPI, "UTR2", null),
                "127.0.0.1"
        ));
        assertEquals(HttpStatus.CONFLICT, dupPayer.getStatus());

        paymentService.payeeConfirmReceipt(5L, 20L, null, "127.0.0.1");

        BusinessException dupPayee = assertThrows(BusinessException.class,
                () -> paymentService.payeeConfirmReceipt(5L, 20L, null, "127.0.0.1"));
        assertEquals(HttpStatus.CONFLICT, dupPayee.getStatus());
    }

    @Test
    void incorrectPaymentAmountZeroOrExceedingBudgetIsRejected() {
        StudentProfile creator = verified(10L, "Creator");
        Project project = new Project(1L, 2L, 10L, 20L, 1L, "Landing Page", new BigDecimal("500.00"), null, Instant.now());
        ReflectionTestUtils.setField(project, "id", 5L);
        PaymentRecord record = new PaymentRecord(5L, 10L, 20L, new BigDecimal("500.00"));
        ReflectionTestUtils.setField(record, "id", 88L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));
        when(paymentRecordRepository.findByProjectIdForUpdate(5L)).thenReturn(Optional.of(record));

        BusinessException zeroAmount = assertThrows(BusinessException.class, () -> paymentService.payerMarkPaid(
                5L, 10L, new ConfirmPaymentRequest(BigDecimal.ZERO, PaymentMethod.UPI, null, null), "127.0.0.1"
        ));
        assertEquals(HttpStatus.BAD_REQUEST, zeroAmount.getStatus());

        BusinessException overBudget = assertThrows(BusinessException.class, () -> paymentService.payerMarkPaid(
                5L, 10L, new ConfirmPaymentRequest(new BigDecimal("999.00"), PaymentMethod.UPI, null, null), "127.0.0.1"
        ));
        assertEquals(HttpStatus.BAD_REQUEST, overBudget.getStatus());
    }

    @Test
    void outsiderAndWrongPartyActionsAreRejectedWithForbidden() {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(1L, 2L, 10L, 20L, 1L, "Mobile UI", new BigDecimal("2000.00"), null, Instant.now());
        ReflectionTestUtils.setField(project, "id", 5L);

        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));
        lenient().when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        lenient().when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(freelancer));

        BusinessException outsiderGet = assertThrows(BusinessException.class,
                () -> paymentService.getOrInitializeProjectPayment(5L, 99L));
        assertEquals(HttpStatus.FORBIDDEN, outsiderGet.getStatus());

        BusinessException payeeMarksPaid = assertThrows(BusinessException.class, () -> paymentService.payerMarkPaid(
                5L, 20L, new ConfirmPaymentRequest(new BigDecimal("2000.00"), PaymentMethod.UPI, null, null), "127.0.0.1"
        ));
        assertEquals(HttpStatus.FORBIDDEN, payeeMarksPaid.getStatus());

        BusinessException payerConfirmsReceipt = assertThrows(BusinessException.class,
                () -> paymentService.payeeConfirmReceipt(5L, 10L, null, "127.0.0.1"));
        assertEquals(HttpStatus.FORBIDDEN, payerConfirmsReceipt.getStatus());
    }

    @Test
    void disputeFlaggingPreservesHistoryAndBlocksPayeeConfirmUntilResolved() {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(1L, 2L, 10L, 20L, 1L, "Landing Page", new BigDecimal("500.00"), null, Instant.now());
        ReflectionTestUtils.setField(project, "id", 5L);
        PaymentRecord record = new PaymentRecord(5L, 10L, 20L, new BigDecimal("500.00"));
        ReflectionTestUtils.setField(record, "id", 88L);

        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(studentProfileRepository.findWithUserByUserId(20L)).thenReturn(Optional.of(freelancer));
        when(studentProfileRepository.findAllById(any())).thenReturn(List.of(creator, freelancer));
        when(projectRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(project));
        when(paymentRecordRepository.findByProjectIdForUpdate(5L)).thenReturn(Optional.of(record));
        when(paymentRecordRepository.save(any(PaymentRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        when(milestoneRepository.findByPaymentRecordIdOrderByIdAsc(88L)).thenReturn(List.of());
        when(historyRepository.findByPaymentRecordIdOrderByCreatedAtDesc(88L)).thenReturn(List.of());

        paymentService.payerMarkPaid(
                5L, 10L,
                new ConfirmPaymentRequest(new BigDecimal("500.00"), PaymentMethod.UPI, "BAD-UTR", null),
                "127.0.0.1"
        );
        PaymentRecordResponse disputed = paymentService.flagDispute(
                5L, 20L, new DisputePaymentRequest("UTR did not match bank statement."), "127.0.0.1"
        );
        assertEquals(PaymentStatus.DISPUTED, disputed.status());

        BusinessException blockedDuringDispute = assertThrows(BusinessException.class,
                () -> paymentService.payeeConfirmReceipt(5L, 20L, null, "127.0.0.1"));
        assertEquals(HttpStatus.CONFLICT, blockedDuringDispute.getStatus());

        PaymentRecordResponse reRecorded = paymentService.payerMarkPaid(
                5L, 10L,
                new ConfirmPaymentRequest(new BigDecimal("500.00"), PaymentMethod.UPI, "GOOD-UTR", "Resent payment"),
                "127.0.0.1"
        );
        assertEquals(PaymentStatus.MARKED_PAID_BY_CREATOR, reRecorded.status());
    }

    @Test
    void concurrentPayerConfirmationsAllowOnlyOneUnderRowLock() throws Exception {
        StudentProfile creator = verified(10L, "Creator");
        StudentProfile freelancer = verified(20L, "Freelancer");
        Project project = new Project(1L, 2L, 10L, 20L, 1L, "Landing Page", new BigDecimal("500.00"), null, Instant.now());
        ReflectionTestUtils.setField(project, "id", 5L);
        PaymentRecord record = new PaymentRecord(5L, 10L, 20L, new BigDecimal("500.00"));
        ReflectionTestUtils.setField(record, "id", 88L);

        ReentrantLock lock = new ReentrantLock();
        when(studentProfileRepository.findWithUserByUserId(10L)).thenReturn(Optional.of(creator));
        when(projectRepository.findByIdForUpdate(5L)).thenAnswer(inv -> {
            lock.lock();
            return Optional.of(project);
        });
        when(paymentRecordRepository.findByProjectIdForUpdate(5L)).thenReturn(Optional.of(record));
        when(paymentRecordRepository.save(any(PaymentRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        when(studentProfileRepository.findAllById(any())).thenReturn(List.of(creator, freelancer));
        when(milestoneRepository.findByPaymentRecordIdOrderByIdAsc(88L)).thenReturn(List.of());
        when(historyRepository.findByPaymentRecordIdOrderByCreatedAtDesc(88L)).thenReturn(List.of());

        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> task = () -> {
                gate.await();
                try {
                    paymentService.payerMarkPaid(
                            5L, 10L,
                            new ConfirmPaymentRequest(new BigDecimal("500.00"), PaymentMethod.UPI, "UTR500", null),
                            "127.0.0.1"
                    );
                    return true;
                } catch (BusinessException ex) {
                    return false;
                } finally {
                    if (lock.isHeldByCurrentThread()) {
                        lock.unlock();
                    }
                }
            };
            Future<Boolean> f1 = pool.submit(task);
            Future<Boolean> f2 = pool.submit(task);
            gate.countDown();

            List<Boolean> outcomes = List.of(f1.get(), f2.get());
            assertEquals(1L, outcomes.stream().filter(Boolean::booleanValue).count());
            assertEquals(PaymentStatus.MARKED_PAID_BY_CREATOR, record.getStatus());
        } finally {
            pool.shutdownNow();
        }
    }
}
