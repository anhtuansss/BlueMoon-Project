package com.bluemoon.service;

import com.bluemoon.dto.payment.BankTransactionResponse;
import com.bluemoon.dto.payment.CreateDonationPaymentRequestDto;
import com.bluemoon.dto.payment.ManualPaymentRequest;
import com.bluemoon.dto.payment.MockSepayWebhookRequest;
import com.bluemoon.dto.payment.PaymentRequestResponse;
import com.bluemoon.dto.payment.PaymentResponse;
import com.bluemoon.dto.payment.SepayWebhookPayload;
import com.bluemoon.security.UserPrincipal;

import java.util.List;

/**
 * Module F06 — thu tiền, QR và đối soát SePay.
 * Nghĩa vụ phí chỉ được đọc/đổi trạng thái qua FeeObligationQueryService và FeeObligationPaymentService của F05.
 * Với cư dân (RESIDENT), mọi thao tác bị giới hạn ở căn hộ hiện tại lấy từ ApartmentQueryService của F03.
 */
public interface PaymentService {
    PaymentResponse recordManualPayment(Long obligationId, ManualPaymentRequest request, Long recordedByAccountId);

    PaymentResponse recordManualDonationPayment(Long donationCampaignId, ManualPaymentRequest request, Long recordedByAccountId);

    List<PaymentResponse> getAllPayments(UserPrincipal viewer, Long apartmentId, Long obligationId, Long donationCampaignId);

    PaymentResponse getPaymentById(UserPrincipal viewer, Long id);

    PaymentResponse reversePayment(Long paymentId, String reason, Long reversedByAccountId);

    PaymentRequestResponse createFeePaymentRequest(Long obligationId, UserPrincipal viewer);

    PaymentRequestResponse createDonationPaymentRequest(Long donationCampaignId, CreateDonationPaymentRequestDto request, UserPrincipal viewer);

    PaymentRequestResponse getPaymentRequestById(Long id, UserPrincipal viewer);

    PaymentRequestResponse cancelPaymentRequest(Long id, UserPrincipal viewer);

    void processWebhook(SepayWebhookPayload payload);

    void processMockWebhook(MockSepayWebhookRequest request);

    List<BankTransactionResponse> getAllBankTransactions(String status);

    BankTransactionResponse getBankTransactionById(Long id);

    PaymentResponse resolveBankTransaction(Long bankTransactionId, Long paymentRequestId, String note, Long resolvedByAccountId);
}
