package com.looptask.application;

import com.looptask.application.dto.AcceptApplicationResponse;
import com.looptask.application.dto.ApplicationResponse;
import com.looptask.application.dto.ApplyTaskRequest;
import com.looptask.application.dto.DecisionNoteRequest;
import com.looptask.common.ApiResponse;
import com.looptask.common.PageResponse;
import com.looptask.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints for submitting, viewing, withdrawing, rejecting, and accepting task applications.
 */
@RestController
@PreAuthorize("hasRole('STUDENT')")
public class ApplicationController {

    private final ApplicationService applicationService;

    public ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @PostMapping("/api/v1/tasks/{taskId}/applications")
    public ResponseEntity<ApiResponse<ApplicationResponse>> applyToTask(
            @PathVariable Long taskId,
            @Valid @RequestBody ApplyTaskRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        ApplicationResponse created = applicationService.applyToTask(taskId, principal.getUserId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Application submitted successfully.", created));
    }

    @GetMapping("/api/v1/tasks/{taskId}/applications")
    public ResponseEntity<ApiResponse<PageResponse<ApplicationResponse>>> listTaskApplications(
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Task applications fetched.",
                applicationService.listTaskApplications(taskId, principal.getUserId(), page, size)
        ));
    }

    @GetMapping("/api/v1/student/applications")
    public ResponseEntity<ApiResponse<PageResponse<ApplicationResponse>>> listMyApplications(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "My applications fetched.",
                applicationService.listMyApplications(principal.getUserId(), status, page, size)
        ));
    }

    @PostMapping("/api/v1/applications/{applicationId}/withdraw")
    public ResponseEntity<ApiResponse<ApplicationResponse>> withdraw(
            @PathVariable Long applicationId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Application withdrawn.",
                applicationService.withdrawApplication(applicationId, principal.getUserId())
        ));
    }

    @PostMapping("/api/v1/applications/{applicationId}/reject")
    public ResponseEntity<ApiResponse<ApplicationResponse>> reject(
            @PathVariable Long applicationId,
            @Valid @RequestBody(required = false) DecisionNoteRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        String note = request != null ? request.decisionNote() : null;
        return ResponseEntity.ok(ApiResponse.ok(
                "Application rejected.",
                applicationService.rejectApplication(applicationId, principal.getUserId(), note)
        ));
    }

    @PostMapping("/api/v1/applications/{applicationId}/accept")
    public ResponseEntity<ApiResponse<AcceptApplicationResponse>> accept(
            @PathVariable Long applicationId,
            @Valid @RequestBody(required = false) DecisionNoteRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        String note = request != null ? request.decisionNote() : null;
        return ResponseEntity.ok(ApiResponse.ok(
                "Application accepted and project created.",
                applicationService.acceptApplication(applicationId, principal.getUserId(), note,
                        servletRequest.getRemoteAddr())
        ));
    }
}
