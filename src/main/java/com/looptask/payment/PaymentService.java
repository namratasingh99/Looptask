package com.looptask.payment;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.notification.NotificationService;
import com.looptask.notification.NotificationType;
import com.looptask.payment.dto.AddMilestoneRequest;
import com.looptask.payment.dto.ConfirmNoteRequest;
import com.looptask.payment.dto.ConfirmPaymentRequest;
import com.looptask.payment.dto.DisputePaymentRequest;
import com.looptask.payment.dto.PaymentHistoryResponse;
import com.looptask.payment.dto.PaymentMilestoneResponse;
import com.looptask.payment.dto.PaymentRecordResponse;
import com.looptask.project.Project;
import com.looptask.project.ProjectRepository;
import com.looptask.project.ProjectStatus;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfileRepository;
import com.looptask.user.Role;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages project payment records, dual-party confirmation rules, milestones, and payment history.
 */
@Service
public class PaymentService {

    private final PaymentRecordRepository paymentRecordRepository;
    private final PaymentMilestoneRepository milestoneRepository;
    private final PaymentHistoryRepository historyRepository;
    private final ProjectRepository projectRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final CollegeVerificationGuard collegeVerificationGuard;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public PaymentService(
            PaymentRecordRepository paymentRecordRepository,
            PaymentMilestoneRepository milestoneRepository,
            PaymentHistoryRepository historyRepository,
            ProjectRepository projectRepository,
            StudentProfileRepository studentProfileRepository,
            CollegeVerificationGuard collegeVerificationGuard,
            NotificationService notificationService,
            AuditService auditService
    ) {
        this.paymentRecordRepository = paymentRecordRepository;
        this.milestoneRepository = milestoneRepository;
        this.historyRepository = historyRepository;
        this.projectRepository = projectRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.collegeVerificationGuard = collegeVerificationGuard;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    @Transactional
    public PaymentRecordResponse getOrInitializeProjectPayment(Long projectId, Long actorUserId) {
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.isParticipant(actorUserId)) {
            throw new BusinessException("Only project participants can view payment tracking details.",
                    HttpStatus.FORBIDDEN);
        }
        PaymentRecord record = getOrCreateLockedRecord(project, actorUserId);
        return buildResponse(record, project);
    }

    @Transactional
    public PaymentRecordResponse payerMarkPaid(
            Long projectId,
            Long actorUserId,
            ConfirmPaymentRequest request,
            String ipAddress
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.getCreatorUserId().equals(actorUserId)) {
            throw new BusinessException("Only the task creator (payer) can record outgoing payment.",
                    HttpStatus.FORBIDDEN);
        }
        if (project.getStatus() == ProjectStatus.CANCELLED) {
            throw new BusinessException("Payments cannot be recorded on a cancelled project.", HttpStatus.CONFLICT);
        }

        PaymentRecord record = getOrCreateLockedRecord(project, actorUserId);
        Instant now = Instant.now();
        String refNote = trimOrNull(request.referenceNote());
        record.markPaidByPayer(request.paidAmount(), request.paymentMethod(), refNote, now);
        PaymentRecord saved = paymentRecordRepository.save(record);

        historyRepository.save(new PaymentHistory(
                saved.getId(),
                actorUserId,
                "PAYER_MARKED_PAID",
                request.paidAmount(),
                refNote,
                trimOrNull(request.note())
        ));

        auditService.record(
                actorUserId, Role.STUDENT.name(), AuditAction.PAYMENT_RECORD_UPDATED,
                "PAYMENT_RECORD", saved.getId(), project.getCollegeId(), ipAddress,
                Map.of("action", "PAYER_MARKED_PAID", "status", saved.getStatus().name())
        );

        notificationService.notify(
                saved.getPayeeUserId(),
                NotificationType.PAYMENT_UPDATED,
                "Payment recorded by creator",
                "Creator marked ₹" + request.paidAmount() + " paid via " + request.paymentMethod()
                        + ". Please verify receipt and confirm.",
                "/pages/project-detail.html?id=" + projectId
        );

        return buildResponse(saved, project);
    }

    @Transactional
    public PaymentRecordResponse payeeConfirmReceipt(
            Long projectId,
            Long actorUserId,
            ConfirmNoteRequest request,
            String ipAddress
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.getFreelancerUserId().equals(actorUserId)) {
            throw new BusinessException("Only the assigned freelancer (payee) can confirm receipt.",
                    HttpStatus.FORBIDDEN);
        }
        if (project.getStatus() == ProjectStatus.CANCELLED) {
            throw new BusinessException("Payments cannot be confirmed on a cancelled project.", HttpStatus.CONFLICT);
        }

        PaymentRecord record = getOrCreateLockedRecord(project, actorUserId);
        Instant now = Instant.now();
        record.confirmReceiptByPayee(now);
        PaymentRecord saved = paymentRecordRepository.save(record);

        String note = request != null ? trimOrNull(request.note()) : null;
        historyRepository.save(new PaymentHistory(
                saved.getId(),
                actorUserId,
                "PAYEE_CONFIRMED_RECEIPT",
                saved.getPaidAmount(),
                saved.getReferenceNote(),
                note
        ));

        auditService.record(
                actorUserId, Role.STUDENT.name(), AuditAction.PAYMENT_RECORD_UPDATED,
                "PAYMENT_RECORD", saved.getId(), project.getCollegeId(), ipAddress,
                Map.of("action", "PAYEE_CONFIRMED_RECEIPT", "status", saved.getStatus().name())
        );

        notificationService.notify(
                saved.getPayerUserId(),
                NotificationType.PAYMENT_UPDATED,
                "Freelancer confirmed payment receipt",
                "Payment status for \"" + project.getTitle() + "\" is now " + saved.getStatus().name() + ".",
                "/pages/project-detail.html?id=" + projectId
        );

        return buildResponse(saved, project);
    }

    @Transactional
    public PaymentRecordResponse flagDispute(
            Long projectId,
            Long actorUserId,
            DisputePaymentRequest request,
            String ipAddress
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.isParticipant(actorUserId)) {
            throw new BusinessException("Only project participants can flag a payment dispute.",
                    HttpStatus.FORBIDDEN);
        }

        PaymentRecord record = getOrCreateLockedRecord(project, actorUserId);
        record.markDisputed();
        PaymentRecord saved = paymentRecordRepository.save(record);

        historyRepository.save(new PaymentHistory(
                saved.getId(),
                actorUserId,
                "DISPUTE_FLAGGED",
                saved.getPaidAmount(),
                saved.getReferenceNote(),
                request.reason().trim()
        ));

        auditService.record(
                actorUserId, Role.STUDENT.name(), AuditAction.PAYMENT_RECORD_UPDATED,
                "PAYMENT_RECORD", saved.getId(), project.getCollegeId(), ipAddress,
                Map.of("action", "DISPUTE_FLAGGED", "reason", request.reason().trim())
        );

        Long counterparty = saved.getPayerUserId().equals(actorUserId)
                ? saved.getPayeeUserId()
                : saved.getPayerUserId();
        notificationService.notify(
                counterparty,
                NotificationType.PAYMENT_UPDATED,
                "Payment dispute flagged",
                "A payment concern was logged on \"" + project.getTitle() + "\": " + request.reason().trim(),
                "/pages/project-detail.html?id=" + projectId
        );

        return buildResponse(saved, project);
    }

    @Transactional
    public PaymentRecordResponse addMilestone(Long projectId, Long actorUserId, AddMilestoneRequest request) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.isParticipant(actorUserId)) {
            throw new BusinessException("Only project participants can add payment milestones.",
                    HttpStatus.FORBIDDEN);
        }
        if (project.getStatus() == ProjectStatus.CANCELLED) {
            throw new BusinessException("Milestones cannot be added to a cancelled project.", HttpStatus.CONFLICT);
        }

        PaymentRecord record = getOrCreateLockedRecord(project, actorUserId);
        if (record.getStatus() == PaymentStatus.CONFIRMED_BY_BOTH) {
            throw new BusinessException("Cannot add milestones after final payment is mutually confirmed.",
                    HttpStatus.CONFLICT);
        }
        BigDecimal existingTotal = milestoneRepository.findByPaymentRecordIdOrderByIdAsc(record.getId())
                .stream()
                .map(PaymentMilestone::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (existingTotal.add(request.amount()).compareTo(record.getAgreedAmount()) > 0) {
            throw new BusinessException("Total milestone amounts cannot exceed the agreed project budget.",
                    HttpStatus.BAD_REQUEST);
        }

        PaymentMilestone savedMilestone = milestoneRepository.save(
                new PaymentMilestone(record.getId(), request.title().trim(), request.amount())
        );
        historyRepository.save(new PaymentHistory(
                record.getId(),
                actorUserId,
                "MILESTONE_ADDED",
                savedMilestone.getAmount(),
                null,
                savedMilestone.getTitle()
        ));
        return buildResponse(record, project);
    }

    @Transactional
    public PaymentRecordResponse confirmMilestoneByPayer(
            Long milestoneId,
            Long actorUserId,
            ConfirmNoteRequest request
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        PaymentMilestone milestone = milestoneRepository.findById(milestoneId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment milestone not found."));
        PaymentRecord record = paymentRecordRepository.findByIdForUpdate(milestone.getPaymentRecordId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment record not found."));
        if (!record.getPayerUserId().equals(actorUserId)) {
            throw new BusinessException("Only the payer can mark a milestone paid.", HttpStatus.FORBIDDEN);
        }
        Project project = projectRepository.findByIdForUpdate(record.getProjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (project.getStatus() == ProjectStatus.CANCELLED) {
            throw new BusinessException("Milestones cannot be confirmed on a cancelled project.", HttpStatus.CONFLICT);
        }

        String refNote = request != null ? trimOrNull(request.referenceNote()) : null;
        milestone.markPaidByPayer(refNote);
        milestoneRepository.save(milestone);

        historyRepository.save(new PaymentHistory(
                record.getId(),
                actorUserId,
                "MILESTONE_PAYER_MARKED_PAID",
                milestone.getAmount(),
                refNote,
                milestone.getTitle()
        ));
        return buildResponse(record, project);
    }

    @Transactional
    public PaymentRecordResponse confirmMilestoneByPayee(
            Long milestoneId,
            Long actorUserId,
            ConfirmNoteRequest request
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        PaymentMilestone milestone = milestoneRepository.findById(milestoneId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment milestone not found."));
        PaymentRecord record = paymentRecordRepository.findByIdForUpdate(milestone.getPaymentRecordId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment record not found."));
        if (!record.getPayeeUserId().equals(actorUserId)) {
            throw new BusinessException("Only the freelancer (payee) can confirm milestone receipt.",
                    HttpStatus.FORBIDDEN);
        }
        Project project = projectRepository.findByIdForUpdate(record.getProjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (project.getStatus() == ProjectStatus.CANCELLED) {
            throw new BusinessException("Milestones cannot be confirmed on a cancelled project.", HttpStatus.CONFLICT);
        }

        milestone.confirmByPayee();
        milestoneRepository.save(milestone);

        historyRepository.save(new PaymentHistory(
                record.getId(),
                actorUserId,
                "MILESTONE_PAYEE_CONFIRMED",
                milestone.getAmount(),
                milestone.getReferenceNote(),
                request != null && StringUtils.hasText(request.note()) ? request.note().trim() : milestone.getTitle()
        ));
        return buildResponse(record, project);
    }

    private PaymentRecord getOrCreateLockedRecord(Project project, Long actorUserId) {
        return paymentRecordRepository.findByProjectIdForUpdate(project.getId())
                .orElseGet(() -> {
                    PaymentRecord created = paymentRecordRepository.save(new PaymentRecord(
                            project.getId(),
                            project.getCreatorUserId(),
                            project.getFreelancerUserId(),
                            project.getAgreedAmount()
                    ));
                    historyRepository.save(new PaymentHistory(
                            created.getId(),
                            actorUserId,
                            "RECORD_INITIALIZED",
                            project.getAgreedAmount(),
                            null,
                            "Payment ledger initialized from agreed project budget."
                    ));
                    return created;
                });
    }

    private PaymentRecordResponse buildResponse(PaymentRecord record, Project project) {
        Map<Long, String> names = new HashMap<>();
        studentProfileRepository.findAllById(List.of(record.getPayerUserId(), record.getPayeeUserId()))
                .forEach(p -> names.put(p.getUserId(), p.getFullName()));

        List<PaymentMilestoneResponse> milestones = milestoneRepository
                .findByPaymentRecordIdOrderByIdAsc(record.getId())
                .stream()
                .map(PaymentMilestoneResponse::from)
                .toList();

        List<PaymentHistoryResponse> history = historyRepository
                .findByPaymentRecordIdOrderByCreatedAtDesc(record.getId())
                .stream()
                .map(h -> PaymentHistoryResponse.from(h, names.getOrDefault(h.getActorUserId(), "Participant")))
                .toList();

        return PaymentRecordResponse.from(
                record,
                project != null ? project.getTaskId() : null,
                project != null ? project.getTitle() : null,
                project != null ? project.getStatus() : null,
                names.getOrDefault(record.getPayerUserId(), "Creator"),
                names.getOrDefault(record.getPayeeUserId(), "Freelancer"),
                milestones,
                history
        );
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
