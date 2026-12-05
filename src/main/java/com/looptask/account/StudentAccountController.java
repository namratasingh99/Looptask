package com.looptask.account;

import com.looptask.account.dto.DeleteStudentAccountRequest;
import com.looptask.common.ApiResponse;
import com.looptask.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated student self-deletion endpoint preserving shared marketplace records via anonymization.
 */
@RestController
@RequestMapping("/api/v1/student/account")
@PreAuthorize("hasRole('STUDENT')")
public class StudentAccountController {

    private final AccountDeletionService accountDeletionService;

    public StudentAccountController(AccountDeletionService accountDeletionService) {
        this.accountDeletionService = accountDeletionService;
    }

    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<Void>> deleteOwnAccount(
            @Valid @RequestBody DeleteStudentAccountRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse,
            Authentication authentication
    ) {
        accountDeletionService.deleteStudentAccount(
                principal.getUserId(), request, httpRequest.getRemoteAddr(),
                httpRequest, httpResponse, authentication
        );
        return ResponseEntity.ok(ApiResponse.ok(
                "Your student account has been permanently deleted and anonymized."
        ));
    }
}
