package com.looptask.college;

import com.looptask.college.dto.RevokeStudentRequest;
import com.looptask.college.dto.StudentVerificationItem;
import com.looptask.college.dto.VerificationDecisionRequest;
import com.looptask.college.dto.VerificationHistoryItem;
import com.looptask.common.ApiResponse;
import com.looptask.common.PageResponse;
import com.looptask.security.CustomUserDetails;
import com.looptask.student.CollegeVerificationStatus;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * College-scoped endpoints restricted strictly to COLLEGE_ADMIN users for
 * reviewing, approving, rejecting, revoking, and inspecting history for their own college.
 */
@RestController
@RequestMapping("/api/v1/college-admin")
@PreAuthorize("hasRole('COLLEGE_ADMIN')")
public class CollegeAdminController {

    private static final int MAX_PAGE_SIZE = 50;

    private final CollegeService collegeService;

    public CollegeAdminController(CollegeService collegeService) {
        this.collegeService = collegeService;
    }

    @GetMapping("/students")
    public ResponseEntity<ApiResponse<PageResponse<StudentVerificationItem>>> listCollegeStudents(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(defaultValue = "ALL") CollegeStudentFilter filter,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        PageResponse<StudentVerificationItem> students = (query != null && !query.isBlank())
                ? collegeService.listCollegeStudents(principal.getCollegeId(), filter, query, pageable)
                : collegeService.listCollegeStudents(principal.getCollegeId(), filter, pageable);
        return ResponseEntity.ok(ApiResponse.ok("College students fetched.", students));
    }

    @PostMapping("/students/{studentUserId}/verify")
    public ResponseEntity<ApiResponse<StudentVerificationItem>> verifyStudent(
            @PathVariable Long studentUserId,
            @Valid @RequestBody(required = false) VerificationDecisionRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        String note = request != null ? request.note() : null;
        StudentVerificationItem updated = collegeService.decideStudentVerification(
                principal, studentUserId, CollegeVerificationStatus.VERIFIED, note, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.ok("Student verified successfully.", updated));
    }

    @PostMapping("/students/{studentUserId}/reject")
    public ResponseEntity<ApiResponse<StudentVerificationItem>> rejectStudent(
            @PathVariable Long studentUserId,
            @Valid @RequestBody VerificationDecisionRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        StudentVerificationItem updated = collegeService.decideStudentVerification(
                principal, studentUserId, CollegeVerificationStatus.REJECTED, request.note(), httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.ok("Student verification rejected.", updated));
    }

    @PostMapping("/students/{studentUserId}/revoke")
    public ResponseEntity<ApiResponse<StudentVerificationItem>> revokeStudent(
            @PathVariable Long studentUserId,
            @Valid @RequestBody RevokeStudentRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        StudentVerificationItem updated = collegeService.revokeStudent(
                principal, studentUserId, request.reason(), httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.ok("Student college association revoked.", updated));
    }

    @GetMapping("/students/{studentUserId}/history")
    public ResponseEntity<ApiResponse<List<VerificationHistoryItem>>> getStudentVerificationHistory(
            @PathVariable Long studentUserId,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        List<VerificationHistoryItem> history = collegeService.getStudentVerificationHistoryForCollege(
                principal, studentUserId, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.ok("Verification history fetched.", history));
    }
}
