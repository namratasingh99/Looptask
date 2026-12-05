package com.looptask.task;

import com.looptask.common.ApiResponse;
import com.looptask.common.PageResponse;
import com.looptask.security.CustomUserDetails;
import com.looptask.task.dto.CreateTaskRequest;
import com.looptask.task.dto.FeaturedTaskResponse;
import com.looptask.task.dto.TaskResponse;
import com.looptask.task.dto.UpdateTaskRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * Endpoints for posting, updating, browsing, and closing marketplace tasks.
 */
@RestController
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping("/api/v1/tasks/featured")
    public ResponseEntity<ApiResponse<List<FeaturedTaskResponse>>> listFeaturedTasks() {
        return ResponseEntity.ok(ApiResponse.ok("Featured tasks fetched.", taskService.listFeaturedPublicTasks()));
    }

    @GetMapping("/api/v1/tasks")
    public ResponseEntity<ApiResponse<PageResponse<TaskResponse>>> browseTasks(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(required = false) TaskCategory category,
            @RequestParam(required = false) TaskType taskType,
            @RequestParam(required = false) Long skillId,
            @RequestParam(required = false) Long collegeId,
            @RequestParam(required = false) TaskVisibility visibility,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(required = false) BigDecimal minBudget,
            @RequestParam(required = false) BigDecimal maxBudget,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Tasks fetched.",
                taskService.browseTasks(
                        principal, query, category, taskType, skillId,
                        collegeId, visibility, status, minBudget, maxBudget, sort, page, size
                )
        ));
    }

    @GetMapping("/api/v1/tasks/{taskId}")
    public ResponseEntity<ApiResponse<TaskResponse>> getTask(
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok("Task fetched.", taskService.getTask(taskId, principal)));
    }

    @GetMapping("/api/v1/student/tasks")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<PageResponse<TaskResponse>>> listMyTasks(
            @AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(required = false) TaskStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "My posted tasks fetched.",
                taskService.listMyTasks(principal.getUserId(), status, page, size)
        ));
    }

    @PostMapping("/api/v1/tasks")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<TaskResponse>> createTask(
            @Valid @RequestBody CreateTaskRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        TaskResponse created = taskService.createTask(principal.getUserId(), request, servletRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Task posted successfully.", created));
    }

    @PutMapping("/api/v1/tasks/{taskId}")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<TaskResponse>> updateTask(
            @PathVariable Long taskId,
            @Valid @RequestBody UpdateTaskRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Task updated.",
                taskService.updateTask(taskId, principal.getUserId(), request)
        ));
    }

    @PostMapping("/api/v1/tasks/{taskId}/close")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<TaskResponse>> closeTask(
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Task closed.",
                taskService.closeTask(taskId, principal.getUserId(), servletRequest.getRemoteAddr())
        ));
    }

    @PostMapping("/api/v1/tasks/{taskId}/cancel")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<TaskResponse>> cancelTask(
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Task cancelled.",
                taskService.cancelTask(taskId, principal.getUserId(), servletRequest.getRemoteAddr())
        ));
    }

    @DeleteMapping("/api/v1/tasks/{taskId}")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<ApiResponse<Void>> deleteTask(
            @PathVariable Long taskId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        taskService.deleteTask(taskId, principal.getUserId());
        return ResponseEntity.ok(ApiResponse.ok("Task deleted."));
    }
}
