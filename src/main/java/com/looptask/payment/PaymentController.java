package com.looptask.payment;

import com.looptask.common.ApiResponse;
import com.looptask.payment.dto.AddMilestoneRequest;
import com.looptask.payment.dto.ConfirmNoteRequest;
import com.looptask.payment.dto.ConfirmPaymentRequest;
import com.looptask.payment.dto.DisputePaymentRequest;
import com.looptask.payment.dto.PaymentRecordResponse;
import com.looptask.security.CustomUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Participant-only endpoints for offline/UPI payment tracking and dual-party confirmation.
 */
@RestController
@PreAuthorize("hasRole('STUDENT')")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping("/api/v1/projects/{projectId}/payment")
    public ResponseEntity<ApiResponse<PaymentRecordResponse>> getPaymentRecord(
            @PathVariable Long projectId,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Payment record fetched.",
                paymentService.getOrInitializeProjectPayment(projectId, principal.getUserId())
        ));
    }

    @PostMapping("/api/v1/projects/{projectId}/payment/payer-confirm")
    public ResponseEntity<ApiResponse<PaymentRecordResponse>> payerConfirm(
            @PathVariable Long projectId,
            @Valid @RequestBody ConfirmPaymentRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Payment recorded by task creator.",
                paymentService.payerMarkPaid(projectId, principal.getUserId(), request, servletRequest.getRemoteAddr())
        ));
    }

    @PostMapping("/api/v1/projects/{projectId}/payment/payee-confirm")
    public ResponseEntity<ApiResponse<PaymentRecordResponse>> payeeConfirm(
            @PathVariable Long projectId,
            @Valid @RequestBody(required = false) ConfirmNoteRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Payment receipt confirmed by freelancer.",
                paymentService.payeeConfirmReceipt(
                        projectId, principal.getUserId(), request, servletRequest.getRemoteAddr()
                )
        ));
    }

    @PostMapping("/api/v1/projects/{projectId}/payment/dispute")
    public ResponseEntity<ApiResponse<PaymentRecordResponse>> flagDispute(
            @PathVariable Long projectId,
            @Valid @RequestBody DisputePaymentRequest request,
            @AuthenticationPrincipal CustomUserDetails principal,
            HttpServletRequest servletRequest
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Payment dispute logged.",
                paymentService.flagDispute(projectId, principal.getUserId(), request, servletRequest.getRemoteAddr())
        ));
    }

    @PostMapping("/api/v1/projects/{projectId}/payment/milestones")
    public ResponseEntity<ApiResponse<PaymentRecordResponse>> addMilestone(
            @PathVariable Long projectId,
            @Valid @RequestBody AddMilestoneRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(
                        "Payment milestone added.",
                        paymentService.addMilestone(projectId, principal.getUserId(), request)
                ));
    }

    @PostMapping("/api/v1/payment-milestones/{milestoneId}/payer-confirm")
    public ResponseEntity<ApiResponse<PaymentRecordResponse>> confirmMilestonePayer(
            @PathVariable Long milestoneId,
            @Valid @RequestBody(required = false) ConfirmNoteRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Milestone marked paid by creator.",
                paymentService.confirmMilestoneByPayer(milestoneId, principal.getUserId(), request)
        ));
    }

    @PostMapping("/api/v1/payment-milestones/{milestoneId}/payee-confirm")
    public ResponseEntity<ApiResponse<PaymentRecordResponse>> confirmMilestonePayee(
            @PathVariable Long milestoneId,
            @Valid @RequestBody(required = false) ConfirmNoteRequest request,
            @AuthenticationPrincipal CustomUserDetails principal
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                "Milestone receipt confirmed by freelancer.",
                paymentService.confirmMilestoneByPayee(milestoneId, principal.getUserId(), request)
        ));
    }
}
