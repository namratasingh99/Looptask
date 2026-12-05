package com.looptask.project;

import com.looptask.common.ApiResponse;
import com.looptask.common.PageResponse;
import com.looptask.project.dto.CancelProjectRequest;
import com.looptask.project.dto.CompleteProjectRequest;
import com.looptask.project.dto.ProjectProgressHistoryResponse;
import com.looptask.project.dto.ProjectResponse;
import com.looptask.project.dto.UpdateProjectProgressRequest;
import com.looptask.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Endpoints for viewing and tracking active student freelance projects.
 */
@RestController
@PreAuthorize("hasRole('STUDENT')")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping("/api/v1/student/projects")
    public ResponseEntity<ApiResponse<PageResponse<ProjectResponse>>> listMyProjects(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(defaultValue = "all") String role,
            @RequestParam(required = false) ProjectStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Projects fetched.",
                projectService.listMyProjects(principal.getUserId(), role, status, page, size)
        ));
    }

    @GetMapping("/api/v1/projects/{projectId}")
    public ResponseEntity<ApiResponse<ProjectResponse>> getProject(
            @PathVariable Long projectId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Project fetched.",
                projectService.getProject(projectId, principal.getUserId())
        ));
    }

    @PatchMapping("/api/v1/projects/{projectId}/progress")
    public ResponseEntity<ApiResponse<ProjectResponse>> updateProgress(
            @PathVariable Long projectId,
            @Valid @RequestBody UpdateProjectProgressRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Project progress updated.",
                projectService.updateProgress(projectId, principal.getUserId(), request)
        ));
    }

    @GetMapping("/api/v1/projects/{projectId}/progress-history")
    public ResponseEntity<ApiResponse<List<ProjectProgressHistoryResponse>>> getProgressHistory(
            @PathVariable Long projectId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Progress history fetched.",
                projectService.getProgressHistory(projectId, principal.getUserId())
        ));
    }

    @PostMapping("/api/v1/projects/{projectId}/complete")
    public ResponseEntity<ApiResponse<ProjectResponse>> completeProject(
            @PathVariable Long projectId,
            @Valid @RequestBody(required = false) CompleteProjectRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Final deliverable approved and project completed.",
                projectService.completeProject(projectId, principal.getUserId(), request, servletRequest.getRemoteAddr())
        ));
    }

    @PostMapping("/api/v1/projects/{projectId}/cancel")
    public ResponseEntity<ApiResponse<ProjectResponse>> cancelProject(
            @PathVariable Long projectId,
            @Valid @RequestBody CancelProjectRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Project cancelled.",
                projectService.cancelProject(projectId, principal.getUserId(), request, servletRequest.getRemoteAddr())
        ));
    }
}
