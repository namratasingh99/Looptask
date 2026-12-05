package com.looptask.dashboard;

import com.looptask.common.ApiResponse;
import com.looptask.dashboard.dto.CollegeAdminOverviewResponse;
import com.looptask.dashboard.dto.StudentDashboardResponse;
import com.looptask.dashboard.dto.SuperAdminOverviewResponse;
import com.looptask.security.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Role-specific overview dashboard endpoints powered by live database counts.
 */
@RestController
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/api/v1/student/dashboard")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<StudentDashboardResponse>> getStudentDashboard(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Student dashboard fetched.",
                dashboardService.getStudentDashboard(principal)
        ));
    }

    @GetMapping("/api/v1/college-admin/overview")
    @PreAuthorize("hasRole('COLLEGE_ADMIN')")
    public ResponseEntity<ApiResponse<CollegeAdminOverviewResponse>> getCollegeAdminOverview(
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "College overview fetched.",
                dashboardService.getCollegeAdminOverview(principal.getCollegeId())
        ));
    }

    @GetMapping("/api/v1/admin/overview")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<SuperAdminOverviewResponse>> getSuperAdminOverview() {
        return ResponseEntity.ok(ApiResponse.ok(
                "Platform overview fetched.",
                dashboardService.getSuperAdminOverview()
        ));
    }
}
