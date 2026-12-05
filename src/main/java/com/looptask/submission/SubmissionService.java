package com.looptask.submission;

import com.looptask.audit.AuditAction;
import com.looptask.audit.AuditService;
import com.looptask.common.exception.BusinessException;
import com.looptask.common.exception.ResourceNotFoundException;
import com.looptask.notification.NotificationService;
import com.looptask.notification.NotificationType;
import com.looptask.project.Project;
import com.looptask.project.ProjectProgressHistory;
import com.looptask.project.ProjectProgressHistoryRepository;
import com.looptask.project.ProjectRepository;
import com.looptask.student.CollegeVerificationGuard;
import com.looptask.student.StudentProfile;
import com.looptask.student.StudentProfileRepository;
import com.looptask.submission.dto.ApproveSubmissionRequest;
import com.looptask.submission.dto.CreateSubmissionRequest;
import com.looptask.submission.dto.SubmissionFileResponse;
import com.looptask.submission.dto.SubmissionResponse;
import com.looptask.user.Role;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Manages versioned work evidence submissions, private file attachments, revision/rejection
 * reviews, and task-creator-controlled progress approvals.
 */
@Service
public class SubmissionService {

    private final SubmissionRepository submissionRepository;
    private final SubmissionFileRepository submissionFileRepository;
    private final SubmissionFileStorageService fileStorageService;
    private final ProjectRepository projectRepository;
    private final ProjectProgressHistoryRepository progressHistoryRepository;
    private final StudentProfileRepository studentProfileRepository;
    private final CollegeVerificationGuard collegeVerificationGuard;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public SubmissionService(
            SubmissionRepository submissionRepository,
            SubmissionFileRepository submissionFileRepository,
            SubmissionFileStorageService fileStorageService,
            ProjectRepository projectRepository,
            ProjectProgressHistoryRepository progressHistoryRepository,
            StudentProfileRepository studentProfileRepository,
            CollegeVerificationGuard collegeVerificationGuard,
            NotificationService notificationService,
            AuditService auditService
    ) {
        this.submissionRepository = submissionRepository;
        this.submissionFileRepository = submissionFileRepository;
        this.fileStorageService = fileStorageService;
        this.projectRepository = projectRepository;
        this.progressHistoryRepository = progressHistoryRepository;
        this.studentProfileRepository = studentProfileRepository;
        this.collegeVerificationGuard = collegeVerificationGuard;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<SubmissionResponse> listProjectSubmissions(Long projectId, Long actorUserId) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.isParticipant(actorUserId)) {
            throw new BusinessException("Only project participants can view submissions.", HttpStatus.FORBIDDEN);
        }
        String freelancerName = resolveStudentName(project.getFreelancerUserId());
        List<Submission> submissions = submissionRepository.findByProjectIdOrderByVersionNumberDesc(projectId);
        if (submissions.isEmpty()) {
            return List.of();
        }
        List<Long> subIds = submissions.stream().map(Submission::getId).toList();
        Map<Long, List<SubmissionFileResponse>> filesBySubmission = submissionFileRepository
                .findBySubmissionIdInOrderByIdAsc(subIds)
                .stream()
                .collect(Collectors.groupingBy(
                        SubmissionFile::getSubmissionId,
                        Collectors.mapping(SubmissionFileResponse::from, Collectors.toList())
                ));

        return submissions.stream()
                .map(s -> SubmissionResponse.from(s, freelancerName, filesBySubmission.getOrDefault(s.getId(), List.of())))
                .toList();
    }

    @Transactional
    public SubmissionResponse submitWork(
            Long projectId,
            Long actorUserId,
            CreateSubmissionRequest request,
            String ipAddress
    ) {
        return submitWork(projectId, actorUserId, request, List.of(), ipAddress);
    }

    @Transactional
    public SubmissionResponse submitWork(
            Long projectId,
            Long actorUserId,
            CreateSubmissionRequest request,
            List<MultipartFile> rawFiles,
            String ipAddress
    ) {
        StudentProfile freelancer = collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Project project = projectRepository.findByIdForUpdate(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.getFreelancerUserId().equals(actorUserId)) {
            throw new BusinessException("Only the assigned freelancer can submit work.", HttpStatus.FORBIDDEN);
        }

        List<MultipartFile> files = rawFiles == null
                ? List.of()
                : rawFiles.stream().filter(f -> f != null && !f.isEmpty()).toList();
        fileStorageService.validateBatch(files);

        project.markSubmitted();

        int nextVersion = submissionRepository.findTopByProjectIdOrderByVersionNumberDesc(projectId)
                .map(s -> s.getVersionNumber() + 1)
                .orElse(1);

        Submission submission = submissionRepository.save(new Submission(
                projectId,
                actorUserId,
                nextVersion,
                request.title().trim(),
                request.summary().trim(),
                trimOrNull(request.completedWork()),
                trimOrNull(request.remainingWork()),
                trimOrNull(request.deliverableUrl()),
                trimOrNull(request.demoUrl()),
                trimOrNull(request.attachmentUrl())
        ));
        projectRepository.save(project);

        List<String> storedPaths = new ArrayList<>();
        List<SubmissionFileResponse> attachedFiles = new ArrayList<>();
        try {
            for (MultipartFile file : files) {
                SubmissionFileStorageService.ValidatedUpload validated = fileStorageService.validateUpload(file);
                String storedFilename = fileStorageService.store(file, validated, projectId, submission.getId());
                storedPaths.add(storedFilename);
                SubmissionFile savedFile = submissionFileRepository.save(new SubmissionFile(
                        submission.getId(),
                        projectId,
                        actorUserId,
                        validated.originalFilename(),
                        storedFilename,
                        validated.contentType(),
                        validated.fileSize()
                ));
                attachedFiles.add(SubmissionFileResponse.from(savedFile));
            }
        } catch (RuntimeException ex) {
            storedPaths.forEach(fileStorageService::deleteQuietly);
            throw ex;
        }

        auditService.record(
                actorUserId,
                Role.STUDENT.name(),
                AuditAction.SUBMISSION_CREATED,
                "SUBMISSION",
                submission.getId(),
                project.getCollegeId(),
                ipAddress,
                Map.of("projectId", projectId, "version", nextVersion, "filesCount", attachedFiles.size())
        );

        notificationService.notify(
                project.getCreatorUserId(),
                NotificationType.SUBMISSION_RECEIVED,
                "Work evidence submitted for review",
                freelancer.getFullName() + " submitted \"" + submission.getTitle() + "\" (v" + nextVersion
                        + ") for \"" + project.getTitle() + "\".",
                "/pages/project-detail.html?id=" + projectId
        );

        return SubmissionResponse.from(submission, freelancer.getFullName(), attachedFiles);
    }

    @Transactional
    public SubmissionResponse approveSubmission(
            Long submissionId,
            Long actorUserId,
            ApproveSubmissionRequest request,
            String ipAddress
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        if (request == null || request.progressPercentage() == null
                || request.progressPercentage() < 0 || request.progressPercentage() > 100) {
            throw new BusinessException("Approved progress percentage must be between 0 and 100.",
                    HttpStatus.BAD_REQUEST);
        }

        Submission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission not found."));
        Project project = projectRepository.findByIdForUpdate(submission.getProjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.getCreatorUserId().equals(actorUserId)) {
            throw new BusinessException("Only the task creator can approve work and update official progress.",
                    HttpStatus.FORBIDDEN);
        }

        Instant now = Instant.now();
        int previousPercentage = project.getProgressPercentage();
        int newPercentage = request.progressPercentage();
        String feedback = trimOrNull(request.feedback());

        submission.approve(actorUserId, newPercentage, feedback, now);
        Submission saved = submissionRepository.save(submission);

        boolean hasRemainingPending = submissionRepository.existsByProjectIdAndStatusAndIdNot(
                project.getId(), SubmissionStatus.PENDING_REVIEW, saved.getId());
        project.approveProgress(
                newPercentage,
                saved.getId(),
                actorUserId,
                feedback != null ? feedback : saved.getTitle(),
                hasRemainingPending,
                now
        );
        projectRepository.save(project);

        progressHistoryRepository.save(new ProjectProgressHistory(
                project.getId(),
                saved.getId(),
                actorUserId,
                previousPercentage,
                newPercentage,
                feedback != null ? feedback : ("Approved \"" + saved.getTitle() + "\""),
                now
        ));

        auditService.record(
                actorUserId,
                Role.STUDENT.name(),
                AuditAction.SUBMISSION_APPROVED,
                "SUBMISSION",
                saved.getId(),
                project.getCollegeId(),
                ipAddress,
                Map.of(
                        "projectId", project.getId(),
                        "previousPercentage", previousPercentage,
                        "newPercentage", newPercentage
                )
        );
        auditService.record(
                actorUserId,
                Role.STUDENT.name(),
                AuditAction.PROJECT_PROGRESS_UPDATED,
                "PROJECT",
                project.getId(),
                project.getCollegeId(),
                ipAddress,
                Map.of("previousPercentage", previousPercentage, "newPercentage", newPercentage)
        );

        notificationService.notify(
                project.getFreelancerUserId(),
                NotificationType.PROGRESS_APPROVED,
                "Submission approved — Progress updated to " + newPercentage + "%",
                "Task creator approved \"" + saved.getTitle() + "\" on \"" + project.getTitle()
                        + "\" (" + previousPercentage + "% -> " + newPercentage + "%).",
                "/pages/project-detail.html?id=" + project.getId()
        );

        return SubmissionResponse.from(
                saved,
                resolveStudentName(saved.getSubmittedByUserId()),
                loadFilesForSubmission(saved.getId())
        );
    }

    @Transactional
    public SubmissionResponse requestRevision(
            Long submissionId,
            Long actorUserId,
            String feedback
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Submission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission not found."));
        Project project = projectRepository.findByIdForUpdate(submission.getProjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.getCreatorUserId().equals(actorUserId)) {
            throw new BusinessException("Only the task creator can request revisions.", HttpStatus.FORBIDDEN);
        }

        Instant now = Instant.now();
        String trimmedFeedback = feedback.trim();
        submission.requestRevision(actorUserId, trimmedFeedback, now);
        Submission saved = submissionRepository.save(submission);

        project.requestRevision(trimmedFeedback);
        projectRepository.save(project);

        auditService.record(
                actorUserId,
                Role.STUDENT.name(),
                AuditAction.SUBMISSION_REVISION_REQUESTED,
                "SUBMISSION",
                saved.getId(),
                project.getCollegeId(),
                null,
                Map.of("projectId", project.getId())
        );

        notificationService.notify(
                project.getFreelancerUserId(),
                NotificationType.REVISION_REQUESTED,
                "Revision requested on your submission",
                "Creator requested changes on \"" + saved.getTitle() + "\": " + trimmedFeedback,
                "/pages/project-detail.html?id=" + project.getId()
        );

        return SubmissionResponse.from(
                saved,
                resolveStudentName(saved.getSubmittedByUserId()),
                loadFilesForSubmission(saved.getId())
        );
    }

    @Transactional
    public SubmissionResponse rejectSubmission(
            Long submissionId,
            Long actorUserId,
            String reason,
            String ipAddress
    ) {
        collegeVerificationGuard.requireVerifiedStudent(actorUserId);
        Submission submission = submissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission not found."));
        Project project = projectRepository.findByIdForUpdate(submission.getProjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.getCreatorUserId().equals(actorUserId)) {
            throw new BusinessException("Only the task creator can reject submissions.", HttpStatus.FORBIDDEN);
        }

        Instant now = Instant.now();
        String trimmedReason = reason.trim();
        submission.reject(actorUserId, trimmedReason, now);
        Submission saved = submissionRepository.save(submission);

        boolean hasRemainingPending = submissionRepository.existsByProjectIdAndStatusAndIdNot(
                project.getId(), SubmissionStatus.PENDING_REVIEW, saved.getId());
        project.syncStatusAfterRejection(hasRemainingPending);
        projectRepository.save(project);

        auditService.record(
                actorUserId,
                Role.STUDENT.name(),
                AuditAction.SUBMISSION_REJECTED,
                "SUBMISSION",
                saved.getId(),
                project.getCollegeId(),
                ipAddress,
                Map.of("projectId", project.getId())
        );

        notificationService.notify(
                project.getFreelancerUserId(),
                NotificationType.SUBMISSION_REJECTED,
                "Submission rejected",
                "Creator rejected \"" + saved.getTitle() + "\" on \"" + project.getTitle()
                        + "\": " + trimmedReason,
                "/pages/project-detail.html?id=" + project.getId()
        );

        return SubmissionResponse.from(
                saved,
                resolveStudentName(saved.getSubmittedByUserId()),
                loadFilesForSubmission(saved.getId())
        );
    }

    @Transactional(readOnly = true)
    public LoadedSubmissionFile loadAuthorizedFile(Long fileId, Long actorUserId) {
        SubmissionFile file = submissionFileRepository.findById(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("Evidence file not found."));
        Project project = projectRepository.findById(file.getProjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Project not found."));
        if (!project.isParticipant(actorUserId)) {
            throw new BusinessException("Only project participants can download submission evidence files.",
                    HttpStatus.FORBIDDEN);
        }
        Resource resource = fileStorageService.loadAsResource(file.getStoredFilename());
        return new LoadedSubmissionFile(file, resource);
    }

    private List<SubmissionFileResponse> loadFilesForSubmission(Long submissionId) {
        return submissionFileRepository.findBySubmissionIdOrderByIdAsc(submissionId)
                .stream()
                .map(SubmissionFileResponse::from)
                .toList();
    }

    private String resolveStudentName(Long userId) {
        return studentProfileRepository.findById(userId)
                .map(StudentProfile::getFullName)
                .orElse("Student");
    }

    private String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    public record LoadedSubmissionFile(SubmissionFile metadata, Resource resource) {
    }
}
