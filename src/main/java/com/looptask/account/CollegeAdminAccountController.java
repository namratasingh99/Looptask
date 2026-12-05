package com.looptask.account;

import com.looptask.account.dto.AdminDeletionRequestResponse;
import com.looptask.account.dto.CollegeAdminDeletionRequestPayload;
import com.looptask.common.ApiResponse;
import com.looptask.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlled deletion-request endpoint for College Administrators.
 * Immediately suspends requester access and notifies Super Admins for review.
 */
@RestController
@RequestMapping("/api/v1/college-admin/account")
@PreAuthorize("hasRole('COLLEGE_ADMIN')")
public class CollegeAdminAccountController {

    private final AccountDeletionService accountDeletionService;

    public CollegeAdminAccountController(AccountDeletionService accountDeletionService) {
        this.accountDeletionService = accountDeletionService;
    }

    @PostMapping("/deletion-request")
    public ResponseEntity<ApiResponse<AdminDeletionRequestResponse>> submitDeletionRequest(
            @Valid @RequestBody CollegeAdminDeletionRequestPayload request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse,
            Authentication authentication
    ) {
        AdminDeletionRequestResponse created = accountDeletionService.submitCollegeAdminDeletionRequest(
                principal.getUserId(), request, httpRequest.getRemoteAddr(),
                httpRequest, httpResponse, authentication
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                "Deletion request submitted. Your College Admin access is now suspended pending Super Admin review.",
                created
        ));
    }
}
