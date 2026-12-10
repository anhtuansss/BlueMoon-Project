package com.bluemoon.controller;

import com.bluemoon.dto.payment.CreateDonationPaymentRequestDto;
import com.bluemoon.dto.payment.ManualPaymentRequest;
import com.bluemoon.dto.payment.PaymentRequestResponse;
import com.bluemoon.dto.payment.PaymentResponse;
import com.bluemoon.dto.payment.ReversePaymentRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * F06 — thu tiền thủ công, tra cứu, đảo thanh toán và yêu cầu thanh toán QR.
 */
@RestController
@RequestMapping("/api/v1")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    // ---- Thu thủ công (BQT/NV) ----

    @PostMapping("/fee-obligations/{id}/payments")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<PaymentResponse>> recordManualPayment(
            @PathVariable("id") Long obligationId,
            @Valid @RequestBody ManualPaymentRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        PaymentResponse response = paymentService.recordManualPayment(obligationId, request, user.getAccountId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(response));
    }

    @PostMapping("/donation-campaigns/{id}/payments")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<PaymentResponse>> recordManualDonationPayment(
            @PathVariable("id") Long donationCampaignId,
            @Valid @RequestBody ManualPaymentRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        PaymentResponse response = paymentService.recordManualDonationPayment(donationCampaignId, request, user.getAccountId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(response));
    }

    // ---- Tra cứu / đảo ----

    @GetMapping("/payments")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<List<PaymentResponse>>> getAllPayments(
            @AuthenticationPrincipal UserPrincipal user,
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) Long householdId,
            @RequestParam(required = false) Long obligationId,
            @RequestParam(required = false) Long donationCampaignId) {
        return ResponseEntity.ok(ApiResponse.success(
                paymentService.getAllPayments(user, apartmentId, householdId, obligationId, donationCampaignId)));
    }

    @GetMapping("/payments/{id}")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PaymentResponse>> getPaymentById(
            @PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getPaymentById(user, id)));
    }

    @PostMapping("/payments/{id}/reverse")
    @PreAuthorize("hasRole('BQT')")
    public ResponseEntity<ApiResponse<PaymentResponse>> reversePayment(
            @PathVariable Long id,
            @Valid @RequestBody ReversePaymentRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(
                paymentService.reversePayment(id, request.getReason(), user.getAccountId())));
    }

    // ---- QR / PaymentRequest ----

    @PostMapping("/fee-obligations/{id}/payment-requests")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PaymentRequestResponse>> createFeePaymentRequest(
            @PathVariable("id") Long obligationId, @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created(paymentService.createFeePaymentRequest(obligationId, user)));
    }

    @PostMapping("/donation-campaigns/{id}/payment-requests")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PaymentRequestResponse>> createDonationPaymentRequest(
            @PathVariable("id") Long donationCampaignId,
            @Valid @RequestBody CreateDonationPaymentRequestDto request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created(paymentService.createDonationPaymentRequest(donationCampaignId, request, user)));
    }

    @GetMapping("/payment-requests/{id}")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PaymentRequestResponse>> getPaymentRequestById(
            @PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getPaymentRequestById(id, user)));
    }

    @PostMapping("/payment-requests/{id}/cancel")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PaymentRequestResponse>> cancelPaymentRequest(
            @PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.cancelPaymentRequest(id, user)));
    }
}
