package com.looptask.college;

import com.looptask.college.dto.RequestCollegeVerificationRequest;
import com.looptask.college.dto.StudentVerificationItem;
import com.looptask.common.ApiResponse;
import com.looptask.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated student endpoint for requesting manual College Admin verification
 * with an active college.
 */
@RestController
@RequestMapping("/api/v1/student/college-verification")
@PreAuthorize("hasRole('STUDENT')")
public class StudentCollegeVerificationController {

    private final CollegeVerificationService collegeVerificationService;

    public StudentCollegeVerificationController(CollegeVerificationService collegeVerificationService) {
        this.collegeVerificationService = collegeVerificationService;
    }

    @PostMapping("/request")
    public ResponseEntity<ApiResponse<StudentVerificationItem>> requestCollegeVerification(
            @Valid @RequestBody RequestCollegeVerificationRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        StudentVerificationItem updated = collegeVerificationService.requestCollegeVerification(
                principal.getUserId(), request.collegeId(), httpRequest.getRemoteAddr()
        );
        return ResponseEntity.ok(ApiResponse.ok("College verification request submitted for College Admin review.", updated));
    }
}
