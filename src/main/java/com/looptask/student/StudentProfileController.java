package com.looptask.student;

import com.looptask.common.ApiResponse;
import com.looptask.security.CustomUserDetails;
import com.looptask.student.dto.PrivateStudentProfileResponse;
import com.looptask.student.dto.PublicStudentProfileResponse;
import com.looptask.student.dto.UpdateStudentProfileRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints for a student's own editable profile and viewing other students' public profiles.
 */
@RestController
public class StudentProfileController {

    private final StudentProfileService studentProfileService;

    public StudentProfileController(StudentProfileService studentProfileService) {
        this.studentProfileService = studentProfileService;
    }

    @GetMapping("/api/v1/student/profile")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<PrivateStudentProfileResponse>> getOwnProfile(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Student profile fetched.",
                studentProfileService.getOwnProfile(principal.getUserId())
        ));
    }

    @PostMapping("/api/v1/student/profile")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<PrivateStudentProfileResponse>> createOrUpdateProfile(
            @Valid @RequestBody UpdateStudentProfileRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Student profile saved.",
                studentProfileService.saveOwnProfile(principal.getUserId(), request)
        ));
    }

    @PutMapping("/api/v1/student/profile")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<PrivateStudentProfileResponse>> updateProfile(
            @Valid @RequestBody UpdateStudentProfileRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Student profile updated.",
                studentProfileService.saveOwnProfile(principal.getUserId(), request)
        ));
    }

    @GetMapping("/api/v1/students/{userId}")
    public ResponseEntity<ApiResponse<PublicStudentProfileResponse>> getPublicProfile(
            @PathVariable Long userId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Public student profile fetched.",
                studentProfileService.getPublicProfile(userId, principal.getUserId())
        ));
    }
}
