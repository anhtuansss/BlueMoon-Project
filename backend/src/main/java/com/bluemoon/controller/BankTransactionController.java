package com.bluemoon.controller;

import com.bluemoon.dto.payment.BankTransactionResponse;
import com.bluemoon.dto.payment.PaymentResponse;
import com.bluemoon.dto.payment.ResolveBankTransactionRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * F06 — tra cứu giao dịch ngân hàng nhận từ SePay và xử lý giao dịch ngoại lệ (BQT/NV).
 */
@RestController
@RequestMapping("/api/v1/bank-transactions")
@PreAuthorize("hasAnyRole('BQT', 'NV')")
public class BankTransactionController {

    private final PaymentService paymentService;

    public BankTransactionController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<BankTransactionResponse>>> list(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getAllBankTransactions(status)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<BankTransactionResponse>> get(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(paymentService.getBankTransactionById(id)));
    }

    @PostMapping("/{id}/resolve")
    public ResponseEntity<ApiResponse<PaymentResponse>> resolve(
            @PathVariable Long id,
            @Valid @RequestBody ResolveBankTransactionRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(
                paymentService.resolveBankTransaction(id, request.getPaymentRequestId(), request.getNote(), user.getAccountId())));
    }
}
