package com.looptask.account;

import com.looptask.account.dto.AdminDeletionDecisionRequest;
import com.looptask.account.dto.AdminDeletionRequestResponse;
import com.looptask.common.ApiResponse;
import com.looptask.common.PageResponse;
import com.looptask.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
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

/**
 * Super Admin endpoints to inspect, approve, reject, or restore suspended College Admin deletion requests.
 */
@RestController
@RequestMapping("/api/v1/admin/deletion-requests")
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class SuperAdminDeletionController {

    private final AccountDeletionService accountDeletionService;

    public SuperAdminDeletionController(AccountDeletionService accountDeletionService) {
        this.accountDeletionService = accountDeletionService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AdminDeletionRequestResponse>>> listRequests(
            @RequestParam(required = false) AdminDeletionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Admin deletion requests fetched.",
                accountDeletionService.listDeletionRequests(status, page, size)
        ));
    }

    @PostMapping("/{requestId}/approve")
    public ResponseEntity<ApiResponse<AdminDeletionRequestResponse>> approve(
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) AdminDeletionDecisionRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        String note = request != null ? request.note() : null;
        AdminDeletionRequestResponse updated = accountDeletionService.approveDeletionRequest(
                requestId, principal.getUserId(), note, httpRequest.getRemoteAddr()
        );
        return ResponseEntity.ok(ApiResponse.ok(
                "College Admin deletion request approved and account anonymized.", updated
        ));
    }

    @PostMapping("/{requestId}/reject")
    public ResponseEntity<ApiResponse<AdminDeletionRequestResponse>> reject(
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) AdminDeletionDecisionRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        String note = request != null ? request.note() : null;
        AdminDeletionRequestResponse updated = accountDeletionService.rejectDeletionRequest(
                requestId, principal.getUserId(), note, httpRequest.getRemoteAddr()
        );
        return ResponseEntity.ok(ApiResponse.ok(
                "Deletion request rejected. Administrator access remains suspended until explicitly restored.",
                updated
        ));
    }

    @PostMapping("/{requestId}/restore-access")
    public ResponseEntity<ApiResponse<AdminDeletionRequestResponse>> restoreAccess(
            @PathVariable Long requestId,
            @Valid @RequestBody(required = false) AdminDeletionDecisionRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest
    ) {
        String note = request != null ? request.note() : null;
        AdminDeletionRequestResponse updated = accountDeletionService.restoreRejectedAdminAccess(
                requestId, principal.getUserId(), note, httpRequest.getRemoteAddr()
        );
        return ResponseEntity.ok(ApiResponse.ok(
                "College Admin access restored.", updated
        ));
    }
}
