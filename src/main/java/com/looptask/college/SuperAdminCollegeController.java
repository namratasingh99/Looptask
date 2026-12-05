package com.looptask.college;

import com.looptask.audit.AuditService;
import com.looptask.college.dto.CollegeAdminInviteResponse;
import com.looptask.college.dto.CollegeResponse;
import com.looptask.college.dto.CollegeStatsResponse;
import com.looptask.college.dto.CreateCollegeRequest;
import com.looptask.college.dto.InviteCollegeAdminRequest;
import com.looptask.college.dto.StudentVerificationItem;
import com.looptask.college.dto.UpdateCollegeDomainRequest;
import com.looptask.college.dto.UpdateCollegeStatusRequest;
import com.looptask.common.ApiResponse;
import com.looptask.common.PageResponse;
import com.looptask.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Platform-level endpoints restricted to SUPER_ADMIN for onboarding colleges,
 * matching unassigned students, inviting College Admins, and inspecting audit logs.
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class SuperAdminCollegeController {

    private static final int MAX_PAGE_SIZE = 50;

    private final CollegeService collegeService;
    private final AuditService auditService;

    public SuperAdminCollegeController(CollegeService collegeService, AuditService auditService) {
        this.collegeService = collegeService;
        this.auditService = auditService;
    }

    @PostMapping("/colleges")
    public ResponseEntity<ApiResponse<CollegeResponse>> createCollege(
            @Valid @RequestBody CreateCollegeRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        CollegeResponse created = collegeService.createCollege(request, principal, httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("College registered successfully.", created));
    }

    @GetMapping("/colleges")
    public ResponseEntity<ApiResponse<PageResponse<CollegeResponse>>> listColleges(
            @RequestParam(required = false) CollegeStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = boundedPageable(page, size);
        return ResponseEntity.ok(
                ApiResponse.ok("Colleges fetched.", collegeService.listColleges(status, pageable))
        );
    }

    @PatchMapping("/colleges/{collegeId}/status")
    public ResponseEntity<ApiResponse<CollegeResponse>> updateCollegeStatus(
            @PathVariable Long collegeId,
            @Valid @RequestBody UpdateCollegeStatusRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        CollegeResponse updated = collegeService.updateCollegeStatus(
                collegeId, request.status(), principal, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.ok("College status updated.", updated));
    }

    @PatchMapping("/colleges/{collegeId}/email-domain")
    public ResponseEntity<ApiResponse<CollegeResponse>> updateCollegeEmailDomain(
            @PathVariable Long collegeId,
            @Valid @RequestBody UpdateCollegeDomainRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        CollegeResponse updated = collegeService.updateCollegeEmailDomain(
                collegeId, request.emailDomain(), principal, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.ok("College approved email domain updated.", updated));
    }

    @GetMapping("/colleges/stats")
    public ResponseEntity<ApiResponse<java.util.List<CollegeStatsResponse>>> listCollegeStats() {
        return ResponseEntity.ok(
                ApiResponse.ok("College statistics fetched.", collegeService.listCollegeStatistics())
        );
    }

    @GetMapping("/students/unassigned")
    public ResponseEntity<ApiResponse<PageResponse<StudentVerificationItem>>> listUnassignedStudents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = boundedPageable(page, size);
        return ResponseEntity.ok(
                ApiResponse.ok("Unassigned students fetched.", collegeService.listUnassignedStudents(pageable))
        );
    }

    @PostMapping("/colleges/{collegeId}/assign-student/{studentUserId}")
    public ResponseEntity<ApiResponse<StudentVerificationItem>> assignStudentToCollege(
            @PathVariable Long collegeId,
            @PathVariable Long studentUserId,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        StudentVerificationItem updated = collegeService.assignStudentToCollege(
                collegeId, studentUserId, principal, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.ok("Student assigned to college.", updated));
    }

    @PostMapping("/college-admins/invite")
    public ResponseEntity<ApiResponse<CollegeAdminInviteResponse>> inviteCollegeAdmin(
            @Valid @RequestBody InviteCollegeAdminRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        CollegeAdminInviteResponse invite = collegeService.inviteCollegeAdmin(request, principal, httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("College Admin invitation link generated.", invite));
    }

    @GetMapping("/audit-logs")
    public ResponseEntity<ApiResponse<PageResponse<AuditService.AuditLogResponse>>> listAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = boundedPageable(page, size);
        return ResponseEntity.ok(
                ApiResponse.ok("Audit logs fetched.", auditService.listRecent(pageable))
        );
    }

    private Pageable boundedPageable(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return PageRequest.of(safePage, safeSize);
    }
}

