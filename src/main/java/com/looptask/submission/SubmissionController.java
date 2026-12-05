package com.looptask.submission;

import com.looptask.common.ApiResponse;
import com.looptask.security.CustomUserDetails;
import com.looptask.submission.dto.ApproveSubmissionRequest;
import com.looptask.submission.dto.CreateSubmissionRequest;
import com.looptask.submission.dto.RevisionFeedbackRequest;
import com.looptask.submission.dto.SubmissionResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Endpoints for submitting work evidence + files, creator reviews, progress approval, and secure file downloads.
 */
@RestController
@PreAuthorize("hasRole('STUDENT')")
public class SubmissionController {

    private final SubmissionService submissionService;

    public SubmissionController(SubmissionService submissionService) {
        this.submissionService = submissionService;
    }

    @GetMapping("/api/v1/projects/{projectId}/submissions")
    public ResponseEntity<ApiResponse<List<SubmissionResponse>>> listSubmissions(
            @PathVariable Long projectId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Submissions fetched.",
                submissionService.listProjectSubmissions(projectId, principal.getUserId())
        ));
    }

    @PostMapping(value = "/api/v1/projects/{projectId}/submissions", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<SubmissionResponse>> submitWorkJson(
            @PathVariable Long projectId,
            @Valid @RequestBody CreateSubmissionRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        SubmissionResponse created = submissionService.submitWork(
                projectId, principal.getUserId(), request, servletRequest.getRemoteAddr()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Work evidence submitted for review.", created));
    }

    @PostMapping(value = "/api/v1/projects/{projectId}/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<SubmissionResponse>> submitWorkMultipart(
            @PathVariable Long projectId,
            @Valid @RequestPart("payload") CreateSubmissionRequest request,
            @RequestPart(value = "files", required = false) List<MultipartFile> files,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        SubmissionResponse created = submissionService.submitWork(
                projectId, principal.getUserId(), request, files, servletRequest.getRemoteAddr()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Work evidence submitted for review.", created));
    }

    @PostMapping("/api/v1/submissions/{submissionId}/request-revision")
    public ResponseEntity<ApiResponse<SubmissionResponse>> requestRevision(
            @PathVariable Long submissionId,
            @Valid @RequestBody RevisionFeedbackRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Revision requested.",
                submissionService.requestRevision(submissionId, principal.getUserId(), request.feedback())
        ));
    }

    @PostMapping("/api/v1/submissions/{submissionId}/reject")
    public ResponseEntity<ApiResponse<SubmissionResponse>> rejectSubmission(
            @PathVariable Long submissionId,
            @Valid @RequestBody RevisionFeedbackRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Submission rejected.",
                submissionService.rejectSubmission(
                        submissionId, principal.getUserId(), request.feedback(), servletRequest.getRemoteAddr()
                )
        ));
    }

    @PostMapping("/api/v1/submissions/{submissionId}/approve")
    public ResponseEntity<ApiResponse<SubmissionResponse>> approveSubmission(
            @PathVariable Long submissionId,
            @Valid @RequestBody ApproveSubmissionRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Submission approved and official project progress updated.",
                submissionService.approveSubmission(
                        submissionId, principal.getUserId(), request, servletRequest.getRemoteAddr()
                )
        ));
    }

    @GetMapping("/api/v1/submissions/files/{fileId}/download")
    public ResponseEntity<Resource> downloadEvidenceFile(
            @PathVariable Long fileId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        SubmissionService.LoadedSubmissionFile loaded = submissionService.loadAuthorizedFile(
                fileId, principal.getUserId()
        );
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        try {
            mediaType = MediaType.parseMediaType(loaded.metadata().getContentType());
        } catch (Exception ignored) {
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(loaded.metadata().getOriginalFilename(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .contentLength(loaded.metadata().getFileSize())
                .body(loaded.resource());
    }
}
