package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.FeeObligationDto;
import com.bluemoon.dto.fee.PayableObligationSnapshot;
import com.bluemoon.dto.payment.CreateDonationPaymentRequestDto;
import com.bluemoon.dto.payment.ManualPaymentRequest;
import com.bluemoon.dto.payment.PaymentRequestResponse;
import com.bluemoon.dto.payment.PaymentResponse;
import com.bluemoon.dto.payment.SepayWebhookPayload;
import com.bluemoon.dto.response.ResidentApartmentScope;
import com.bluemoon.entity.BankTransaction;
import com.bluemoon.entity.DonationCampaign;
import com.bluemoon.entity.Payment;
import com.bluemoon.entity.PaymentRequest;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.BankTransactionRepository;
import com.bluemoon.repository.DonationCampaignRepository;
import com.bluemoon.repository.PaymentRepository;
import com.bluemoon.repository.PaymentRequestRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
import com.bluemoon.service.FeeObligationPaymentService;
import com.bluemoon.service.FeeObligationQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/**
 * Unit test (Mockito, không cần MySQL) cho nghiệp vụ F06. Các service F05/F03 được mock;
 * test này KHÔNG kiểm chứng ràng buộc DB thật (CHECK/UNIQUE) — phần đó nằm ở integration test cần MySQL.
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    private static final String ACCOUNT = "9704-TEST-ACCOUNT";

    @Mock PaymentRepository paymentRepository;
    @Mock PaymentRequestRepository paymentRequestRepository;
    @Mock BankTransactionRepository bankTransactionRepository;
    @Mock DonationCampaignRepository donationCampaignRepository;
    @Mock FeeObligationQueryService feeObligationQueryService;
    @Mock FeeObligationPaymentService feeObligationPaymentService;
    @Mock ApartmentQueryService apartmentQueryService;

    PaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PaymentServiceImpl(paymentRepository, paymentRequestRepository, bankTransactionRepository,
                donationCampaignRepository, feeObligationQueryService, feeObligationPaymentService, apartmentQueryService);
        ReflectionTestUtils.setField(service, "bankId", "TESTBANK");
        ReflectionTestUtils.setField(service, "bankAccountNumber", ACCOUNT);
        ReflectionTestUtils.setField(service, "bankAccountName", "TEST NAME");
        ReflectionTestUtils.setField(service, "qrTimeoutMinutes", 30L);

        lenient().when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(900L);
            }
            return p;
        });
        lenient().when(paymentRequestRepository.save(any(PaymentRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(paymentRequestRepository.saveAndFlush(any(PaymentRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(bankTransactionRepository.save(any(BankTransaction.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(bankTransactionRepository.saveAndFlush(any(BankTransaction.class))).thenAnswer(inv -> {
            BankTransaction t = inv.getArgument(0);
            t.setId(77L);
            return t;
        });
        lenient().when(apartmentQueryService.findAllActiveApartments()).thenReturn(List.of());
    }

    // ---------- helpers ----------

    private static PayableObligationSnapshot obligation(long id, long apartmentId, String due) {
        return new PayableObligationSnapshot(id, 1L, apartmentId, new BigDecimal(due), LocalDate.now().plusDays(10), "UNPAID");
    }

    private static ManualPaymentRequest manual(String amount, String method) {
        ManualPaymentRequest r = new ManualPaymentRequest();
        r.setAmount(new BigDecimal(amount));
        r.setMethod(method);
        return r;
    }

    private static UserPrincipal user(long accountId, String role) {
        return new UserPrincipal(accountId, accountId + 100, "u" + accountId, "", role);
    }

    private static PaymentRequest pendingRequest(long id, Long obligationId, Long donationId, String amount, String reference) {
        PaymentRequest pr = new PaymentRequest();
        pr.setId(id);
        pr.setObligationId(obligationId);
        pr.setDonationCampaignId(donationId);
        pr.setApartmentId(5L);
        pr.setAmount(new BigDecimal(amount));
        pr.setPaymentReference(reference);
        pr.setStatus(PaymentRequest.RequestStatus.PENDING);
        pr.setExpiresAt(LocalDateTime.now().plusMinutes(20));
        return pr;
    }

    private static SepayWebhookPayload webhook(long id, String amount, String content) {
        SepayWebhookPayload p = new SepayWebhookPayload();
        p.setId(id);
        p.setAccountNumber(ACCOUNT);
        p.setTransferType("in");
        p.setTransferAmount(new BigDecimal(amount));
        p.setContent(content);
        p.setTransactionDate("2026-12-01 10:15:30");
        return p;
    }

    private static DonationCampaign donation(long id, DonationCampaign.DonationStatus status) {
        DonationCampaign c = new DonationCampaign();
        c.setId(id);
        c.setTitle("Quỹ " + id);
        c.setStatus(status);
        return c;
    }

    private static AppException assertApp(HttpStatus status, String code, Runnable action) {
        AppException e = assertThrows(AppException.class, action::run);
        assertEquals(code, e.getErrorCode());
        assertEquals(status, e.getStatus());
        return e;
    }

    // ---------- thu thủ công ----------

    @Test
    void manualPaymentCreatesConfirmedManualPaymentAndMarksObligationPaid() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "493500"));
        PaymentRequest pendingQr = pendingRequest(1L, 10L, null, "493500", "BMF10AAAAAA");
        when(paymentRequestRepository.findByObligationIdAndStatus(10L, PaymentRequest.RequestStatus.PENDING))
                .thenReturn(Optional.of(pendingQr));

        PaymentResponse response = service.recordManualPayment(10L, manual("493500", "cash"), 2L);

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).saveAndFlush(saved.capture());
        Payment p = saved.getValue();
        assertEquals(Payment.PaymentMethod.CASH, p.getPaymentMethod());
        assertEquals(Payment.PaymentSource.MANUAL, p.getPaymentSource());
        assertEquals(Payment.PaymentStatus.CONFIRMED, p.getPaymentStatus());
        assertEquals(2L, p.getRecordedByAccountId());
        assertEquals(5L, p.getApartmentId());
        assertNull(p.getDonationCampaignId());
        verify(feeObligationPaymentService).markPaid(10L);
        // QR còn chờ bị hủy (không MATCHED, vì CHECK của DB cấm MATCHED thiếu matched_at)
        assertEquals(PaymentRequest.RequestStatus.CANCELLED, pendingQr.getStatus());
        assertNull(pendingQr.getMatchedAt());
        assertEquals("CASH", response.getPaymentMethod());
    }

    @Test
    void manualPaymentRejectsAmountThatDiffersFromAmountDue() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "493500"));

        assertApp(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_PAYMENT_AMOUNT",
                () -> service.recordManualPayment(10L, manual("400000", "CASH"), 2L));

        verify(paymentRepository, never()).saveAndFlush(any());
        verify(feeObligationPaymentService, never()).markPaid(any());
    }

    @Test
    void manualPaymentRejectsQrMethodAndMissingRecorder() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "100"));

        assertApp(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_METHOD",
                () -> service.recordManualPayment(10L, manual("100", "QR"), 2L));
        assertApp(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                () -> service.recordManualPayment(10L, manual("100", "CASH"), null));
    }

    @Test
    void manualPaymentTurnsUniqueViolationIntoAlreadyPaidConflict() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "100"));
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenThrow(new DataIntegrityViolationException("uq"));

        assertApp(HttpStatus.CONFLICT, "OBLIGATION_ALREADY_PAID",
                () -> service.recordManualPayment(10L, manual("100", "CASH"), 2L));
        verify(feeObligationPaymentService, never()).markPaid(any());
    }

    @Test
    void manualPaymentPropagatesAlreadyPaidFromFeeModule() {
        when(feeObligationQueryService.getPayableObligation(10L))
                .thenThrow(new AppException("OBLIGATION_ALREADY_PAID", "đã trả", HttpStatus.CONFLICT));

        assertApp(HttpStatus.CONFLICT, "OBLIGATION_ALREADY_PAID",
                () -> service.recordManualPayment(10L, manual("100", "CASH"), 2L));
    }

    @Test
    void manualPaymentRejectsFuturePaidAt() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "100"));
        ManualPaymentRequest request = manual("100", "CASH");
        request.setPaidAt(LocalDateTime.now().plusDays(1));

        assertApp(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_PAID_AT", () -> service.recordManualPayment(10L, request, 2L));
    }

    // ---------- đóng góp thủ công ----------

    @Test
    void donationPaymentRequiresActiveCampaignApartmentAndWholeAmount() {
        when(donationCampaignRepository.findById(3L)).thenReturn(Optional.of(donation(3, DonationCampaign.DonationStatus.CLOSED)));
        ManualPaymentRequest request = manual("200000", "CASH");
        request.setApartmentId(5L);
        assertApp(HttpStatus.CONFLICT, "CAMPAIGN_CLOSED", () -> service.recordManualDonationPayment(3L, request, 2L));

        when(donationCampaignRepository.findById(4L)).thenReturn(Optional.of(donation(4, DonationCampaign.DonationStatus.ACTIVE)));
        ManualPaymentRequest noApartment = manual("200000", "CASH");
        assertApp(HttpStatus.BAD_REQUEST, "APARTMENT_REQUIRED", () -> service.recordManualDonationPayment(4L, noApartment, 2L));

        ManualPaymentRequest fractional = manual("1000.5", "CASH");
        fractional.setApartmentId(5L);
        assertApp(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_DONATION_AMOUNT", () -> service.recordManualDonationPayment(4L, fractional, 2L));
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void donationPaymentIsSavedWithoutObligation() {
        when(donationCampaignRepository.findById(4L)).thenReturn(Optional.of(donation(4, DonationCampaign.DonationStatus.ACTIVE)));
        ManualPaymentRequest request = manual("200000", "BANK_TRANSFER");
        request.setApartmentId(5L);

        service.recordManualDonationPayment(4L, request, 2L);

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).saveAndFlush(saved.capture());
        assertEquals(4L, saved.getValue().getDonationCampaignId());
        assertNull(saved.getValue().getObligationId());
        verify(feeObligationPaymentService, never()).markPaid(any());
    }

    // ---------- đảo thanh toán ----------

    @Test
    void reversePaymentMarksReversedAndRecalculatesObligation() {
        Payment payment = new Payment();
        payment.setId(50L);
        payment.setObligationId(10L);
        payment.setApartmentId(5L);
        payment.setAmount(new BigDecimal("100"));
        payment.setPaymentMethod(Payment.PaymentMethod.CASH);
        payment.setPaymentStatus(Payment.PaymentStatus.CONFIRMED);
        payment.setPaymentSource(Payment.PaymentSource.MANUAL);
        when(paymentRepository.findById(50L)).thenReturn(Optional.of(payment));

        PaymentResponse response = service.reversePayment(50L, "  nhập nhầm  ", 1L);

        assertEquals("REVERSED", response.getPaymentStatus());
        assertEquals("nhập nhầm", payment.getReversalReason());
        assertEquals(1L, payment.getReversedByAccountId());
        assertNotNull(payment.getReversedAt());
        verify(feeObligationPaymentService).recalculateAfterReversal(10L);
    }

    @Test
    void reversePaymentRejectsBlankReasonAndSecondReversal() {
        assertApp(HttpStatus.BAD_REQUEST, "REVERSAL_REASON_REQUIRED", () -> service.reversePayment(50L, " ", 1L));

        Payment already = new Payment();
        already.setPaymentStatus(Payment.PaymentStatus.REVERSED);
        when(paymentRepository.findById(51L)).thenReturn(Optional.of(already));
        assertApp(HttpStatus.CONFLICT, "PAYMENT_ALREADY_REVERSED", () -> service.reversePayment(51L, "x", 1L));
        verify(feeObligationPaymentService, never()).recalculateAfterReversal(any());
    }

    @Test
    void reversingDonationPaymentDoesNotTouchObligation() {
        Payment payment = new Payment();
        payment.setId(52L);
        payment.setDonationCampaignId(4L);
        payment.setApartmentId(5L);
        payment.setAmount(new BigDecimal("100"));
        payment.setPaymentMethod(Payment.PaymentMethod.CASH);
        payment.setPaymentStatus(Payment.PaymentStatus.CONFIRMED);
        payment.setPaymentSource(Payment.PaymentSource.MANUAL);
        when(paymentRepository.findById(52L)).thenReturn(Optional.of(payment));

        service.reversePayment(52L, "sai", 1L);

        verify(feeObligationPaymentService, never()).recalculateAfterReversal(any());
    }

    // ---------- QR ----------

    @Test
    void residentCannotCreateQrForAnotherApartment() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "100"));
        when(apartmentQueryService.getCurrentApartmentForAccount(7L)).thenReturn(new ResidentApartmentScope(7L, 107L, 99L));

        assertApp(HttpStatus.FORBIDDEN, "RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                () -> service.createFeePaymentRequest(10L, user(7, "RESIDENT")));
        verify(paymentRequestRepository, never()).save(any());
    }

    @Test
    void residentWithoutApartmentIsForbidden() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "100"));
        when(apartmentQueryService.getCurrentApartmentForAccount(7L)).thenReturn(new ResidentApartmentScope(7L, 107L, null));

        assertApp(HttpStatus.FORBIDDEN, "RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                () -> service.createFeePaymentRequest(10L, user(7, "RESIDENT")));
    }

    @Test
    void feeQrUsesObligationAmountAndAlphanumericReference() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "493500"));
        when(apartmentQueryService.getCurrentApartmentForAccount(7L)).thenReturn(new ResidentApartmentScope(7L, 107L, 5L));
        when(paymentRequestRepository.findByObligationIdAndStatus(10L, PaymentRequest.RequestStatus.PENDING)).thenReturn(Optional.empty());

        PaymentRequestResponse response = service.createFeePaymentRequest(10L, user(7, "RESIDENT"));

        assertEquals(new BigDecimal("493500"), response.getAmount());
        assertTrue(response.getPaymentReference().matches("BMF10[A-Z0-9]{6}"), response.getPaymentReference());
        assertEquals("PENDING", response.getStatus());
        assertTrue(response.getQrCodeUrl().contains("TESTBANK-" + ACCOUNT));
        assertTrue(response.getQrCodeUrl().contains("amount=493500"));
        ArgumentCaptor<PaymentRequest> saved = ArgumentCaptor.forClass(PaymentRequest.class);
        verify(paymentRequestRepository).save(saved.capture());
        assertEquals(7L, saved.getValue().getCreatedByAccountId());
        assertTrue(saved.getValue().getExpiresAt().isAfter(LocalDateTime.now().plusMinutes(29)));
    }

    @Test
    void feeQrReusesPendingRequestThatIsStillValid() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "100"));
        PaymentRequest existing = pendingRequest(1L, 10L, null, "100", "BMF10ABCDEF");
        when(paymentRequestRepository.findByObligationIdAndStatus(10L, PaymentRequest.RequestStatus.PENDING)).thenReturn(Optional.of(existing));

        PaymentRequestResponse response = service.createFeePaymentRequest(10L, user(2, "NV"));

        assertEquals("BMF10ABCDEF", response.getPaymentReference());
        verify(paymentRequestRepository, never()).save(any());
    }

    @Test
    void feeQrExpiresStaleRequestBeforeCreatingNewOne() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "100"));
        PaymentRequest stale = pendingRequest(1L, 10L, null, "100", "BMF10OLDOLD");
        stale.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        when(paymentRequestRepository.findByObligationIdAndStatus(10L, PaymentRequest.RequestStatus.PENDING)).thenReturn(Optional.of(stale));

        PaymentRequestResponse response = service.createFeePaymentRequest(10L, user(2, "NV"));

        assertEquals(PaymentRequest.RequestStatus.EXPIRED, stale.getStatus());
        assertNotEquals("BMF10OLDOLD", response.getPaymentReference());
        verify(paymentRequestRepository).saveAndFlush(stale);
    }

    @Test
    void donationQrForResidentAlwaysUsesOwnApartment() {
        when(donationCampaignRepository.findById(4L)).thenReturn(Optional.of(donation(4, DonationCampaign.DonationStatus.ACTIVE)));
        when(apartmentQueryService.getCurrentApartmentForAccount(7L)).thenReturn(new ResidentApartmentScope(7L, 107L, 5L));
        CreateDonationPaymentRequestDto request = new CreateDonationPaymentRequestDto();
        request.setAmount(new BigDecimal("200000"));

        PaymentRequestResponse response = service.createDonationPaymentRequest(4L, request, user(7, "RESIDENT"));
        assertEquals(5L, response.getApartmentId());
        assertTrue(response.getPaymentReference().startsWith("BMD4"));

        request.setApartmentId(6L);
        assertApp(HttpStatus.FORBIDDEN, "RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                () -> service.createDonationPaymentRequest(4L, request, user(7, "RESIDENT")));
    }

    @Test
    void cancelOnlyWorksOnPendingAndRespectsResidentScope() {
        PaymentRequest matched = pendingRequest(1L, 10L, null, "100", "BMF10XXXXXX");
        matched.setStatus(PaymentRequest.RequestStatus.MATCHED);
        when(paymentRequestRepository.findById(1L)).thenReturn(Optional.of(matched));
        assertApp(HttpStatus.CONFLICT, "INVALID_REQUEST_STATUS", () -> service.cancelPaymentRequest(1L, user(2, "NV")));

        PaymentRequest pending = pendingRequest(2L, 10L, null, "100", "BMF10YYYYYY");
        when(paymentRequestRepository.findById(2L)).thenReturn(Optional.of(pending));
        // QR phí thuộc hộ gia đình: khoản phí 10 không nằm trong công nợ của hộ cư dân nên bị từ chối
        assertApp(HttpStatus.FORBIDDEN, "RESIDENT_APARTMENT_SCOPE_FORBIDDEN", () -> service.cancelPaymentRequest(2L, user(7, "RESIDENT")));
        assertApp(HttpStatus.FORBIDDEN, "RESIDENT_APARTMENT_SCOPE_FORBIDDEN", () -> service.getPaymentRequestById(2L, user(7, "RESIDENT")));

        PaymentRequestResponse response = service.cancelPaymentRequest(2L, user(2, "NV"));
        assertEquals("CANCELLED", response.getStatus());
    }

    @Test
    void readingExpiredPendingRequestMarksItExpired() {
        PaymentRequest stale = pendingRequest(3L, 10L, null, "100", "BMF10ZZZZZZ");
        stale.setExpiresAt(LocalDateTime.now().minusSeconds(5));
        when(paymentRequestRepository.findById(3L)).thenReturn(Optional.of(stale));

        assertEquals("EXPIRED", service.getPaymentRequestById(3L, user(2, "BQT")).getStatus());
    }

    // ---------- webhook / đối soát ----------

    @Test
    void webhookMatchesPendingRequestAndCreatesAutomaticQrPayment() {
        PaymentRequest pr = pendingRequest(11L, 10L, null, "493500", "BMF10ABCDEF");
        when(paymentRequestRepository.findByStatus(PaymentRequest.RequestStatus.PENDING)).thenReturn(List.of(pr));

        // Ngân hàng thường bỏ ký tự đặc biệt/đổi chữ hoa thường trong nội dung chuyển khoản.
        service.processWebhook(webhook(1001, "493500", "CT DEN: bmf10-abc def nop phi"));

        ArgumentCaptor<Payment> payment = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).saveAndFlush(payment.capture());
        Payment p = payment.getValue();
        assertEquals(Payment.PaymentMethod.QR, p.getPaymentMethod());
        assertEquals(Payment.PaymentSource.AUTOMATIC, p.getPaymentSource());
        assertEquals(11L, p.getPaymentRequestId(), "QR payment bắt buộc có payment_request_id (CHECK của DB)");
        assertNull(p.getRecordedByAccountId());
        assertEquals(LocalDateTime.of(2026, 12, 1, 10, 15, 30), p.getPaidAt());

        assertEquals(PaymentRequest.RequestStatus.MATCHED, pr.getStatus());
        assertEquals(LocalDateTime.of(2026, 12, 1, 10, 15, 30), pr.getMatchedAt(), "MATCHED bắt buộc có matched_at (CHECK của DB)");
        verify(feeObligationPaymentService).markPaid(10L);

        ArgumentCaptor<BankTransaction> tx = ArgumentCaptor.forClass(BankTransaction.class);
        verify(bankTransactionRepository, atLeastOnce()).save(tx.capture());
        BankTransaction last = tx.getValue();
        assertEquals(BankTransaction.ProcessingStatus.MATCHED, last.getProcessingStatus());
        assertEquals(900L, last.getPaymentId(), "MATCHED bắt buộc có payment_id (CHECK của DB)");
    }

    @Test
    void webhookWithKnownExternalIdIsIgnored() {
        when(bankTransactionRepository.existsByExternalTransactionId("1001")).thenReturn(true);

        service.processWebhook(webhook(1001, "100", "x"));

        verify(bankTransactionRepository, never()).saveAndFlush(any());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void webhookWithoutIdOrPositiveAmountIsRejected() {
        assertApp(HttpStatus.BAD_REQUEST, "INVALID_WEBHOOK_PAYLOAD", () -> service.processWebhook(new SepayWebhookPayload()));
        assertApp(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_AMOUNT", () -> service.processWebhook(webhook(5, "0", "x")));
        verify(bankTransactionRepository, never()).saveAndFlush(any());
    }

    private BankTransaction lastSavedTransaction() {
        ArgumentCaptor<BankTransaction> tx = ArgumentCaptor.forClass(BankTransaction.class);
        verify(bankTransactionRepository, atLeastOnce()).save(tx.capture());
        return tx.getValue();
    }

    @Test
    void webhookToWrongAccountOrOutgoingMoneyIsInvalid() {
        SepayWebhookPayload wrongAccount = webhook(1, "100", "BMF10ABCDEF");
        wrongAccount.setAccountNumber("OTHER");
        service.processWebhook(wrongAccount);
        assertEquals(BankTransaction.ProcessingStatus.INVALID, lastSavedTransaction().getProcessingStatus());

        SepayWebhookPayload outgoing = webhook(2, "100", "BMF10ABCDEF");
        outgoing.setTransferType("out");
        service.processWebhook(outgoing);
        assertEquals(BankTransaction.ProcessingStatus.INVALID, lastSavedTransaction().getProcessingStatus());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void webhookWithoutKnownReferenceIsUnmatched() {
        when(paymentRequestRepository.findByStatus(PaymentRequest.RequestStatus.PENDING)).thenReturn(List.of());

        service.processWebhook(webhook(3, "100", "chuyen tien an trua"));

        assertEquals(BankTransaction.ProcessingStatus.UNMATCHED, lastSavedTransaction().getProcessingStatus());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void webhookMatchingTwoPendingRequestsIsUnmatchedNotGuessed() {
        PaymentRequest a = pendingRequest(1L, 10L, null, "100", "BMF10AAAAAA");
        PaymentRequest b = pendingRequest(2L, 11L, null, "100", "BMF11BBBBBB");
        when(paymentRequestRepository.findByStatus(PaymentRequest.RequestStatus.PENDING)).thenReturn(List.of(a, b));

        service.processWebhook(webhook(4, "100", "BMF10AAAAAA BMF11BBBBBB"));

        assertEquals(BankTransaction.ProcessingStatus.UNMATCHED, lastSavedTransaction().getProcessingStatus());
        verify(paymentRepository, never()).saveAndFlush(any());
        assertEquals(PaymentRequest.RequestStatus.PENDING, a.getStatus());
    }

    @Test
    void webhookWithWrongAmountIsInvalidAndKeepsRequestPending() {
        PaymentRequest pr = pendingRequest(11L, 10L, null, "493500", "BMF10ABCDEF");
        when(paymentRequestRepository.findByStatus(PaymentRequest.RequestStatus.PENDING)).thenReturn(List.of(pr));

        service.processWebhook(webhook(5, "400000", "BMF10ABCDEF"));

        assertEquals(BankTransaction.ProcessingStatus.INVALID, lastSavedTransaction().getProcessingStatus());
        assertEquals(PaymentRequest.RequestStatus.PENDING, pr.getStatus());
        verify(paymentRepository, never()).saveAndFlush(any());
        verify(feeObligationPaymentService, never()).markPaid(any());
    }

    @Test
    void webhookAfterExpiryMarksRequestExpiredAndTransactionInvalid() {
        PaymentRequest pr = pendingRequest(11L, 10L, null, "100", "BMF10ABCDEF");
        pr.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        when(paymentRequestRepository.findByStatus(PaymentRequest.RequestStatus.PENDING)).thenReturn(List.of(pr));

        service.processWebhook(webhook(6, "100", "BMF10ABCDEF"));

        assertEquals(PaymentRequest.RequestStatus.EXPIRED, pr.getStatus());
        assertEquals(BankTransaction.ProcessingStatus.INVALID, lastSavedTransaction().getProcessingStatus());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void webhookForObligationAlreadyPaidElsewhereIsInvalidNotDoublePaid() {
        PaymentRequest pr = pendingRequest(11L, 10L, null, "100", "BMF10ABCDEF");
        when(paymentRequestRepository.findByStatus(PaymentRequest.RequestStatus.PENDING)).thenReturn(List.of(pr));
        when(feeObligationQueryService.getPayableObligation(10L))
                .thenThrow(new AppException("OBLIGATION_ALREADY_PAID", "đã trả", HttpStatus.CONFLICT));

        service.processWebhook(webhook(7, "100", "BMF10ABCDEF"));

        BankTransaction tx = lastSavedTransaction();
        assertEquals(BankTransaction.ProcessingStatus.INVALID, tx.getProcessingStatus());
        assertNull(tx.getPaymentId());
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void webhookForDonationRequestRecordsDonationPayment() {
        PaymentRequest pr = pendingRequest(12L, null, 4L, "200000", "BMD4ABCDEF");
        when(paymentRequestRepository.findByStatus(PaymentRequest.RequestStatus.PENDING)).thenReturn(List.of(pr));
        when(donationCampaignRepository.findById(4L)).thenReturn(Optional.of(donation(4, DonationCampaign.DonationStatus.ACTIVE)));

        service.processWebhook(webhook(8, "200000", "BMD4ABCDEF ung ho"));

        ArgumentCaptor<Payment> payment = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).saveAndFlush(payment.capture());
        assertEquals(4L, payment.getValue().getDonationCampaignId());
        assertNull(payment.getValue().getObligationId());
        verify(feeObligationPaymentService, never()).markPaid(any());
    }

    // ---------- xử lý giao dịch ngoại lệ ----------

    private BankTransaction unmatchedTx(BankTransaction.ProcessingStatus status, String amount) {
        BankTransaction tx = new BankTransaction();
        tx.setId(77L);
        tx.setExternalTransactionId("X1");
        tx.setAccountNumber(ACCOUNT);
        tx.setAmount(new BigDecimal(amount));
        tx.setDirection(BankTransaction.Direction.IN);
        tx.setTransactionDate(LocalDateTime.of(2026, 12, 2, 8, 0));
        tx.setProcessingStatus(status);
        return tx;
    }

    @Test
    void resolveLinksUnmatchedTransactionToRequestAndCreatesManualQrPayment() {
        BankTransaction tx = unmatchedTx(BankTransaction.ProcessingStatus.UNMATCHED, "493500");
        PaymentRequest pr = pendingRequest(11L, 10L, null, "493500", "BMF10ABCDEF");
        pr.setStatus(PaymentRequest.RequestStatus.EXPIRED);
        when(bankTransactionRepository.findById(77L)).thenReturn(Optional.of(tx));
        when(paymentRequestRepository.findById(11L)).thenReturn(Optional.of(pr));

        PaymentResponse response = service.resolveBankTransaction(77L, 11L, "khách nhập sai nội dung", 2L);

        ArgumentCaptor<Payment> payment = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).saveAndFlush(payment.capture());
        assertEquals(Payment.PaymentMethod.QR, payment.getValue().getPaymentMethod());
        assertEquals(Payment.PaymentSource.MANUAL, payment.getValue().getPaymentSource());
        assertEquals(2L, payment.getValue().getRecordedByAccountId());
        assertEquals(11L, payment.getValue().getPaymentRequestId());
        assertEquals(PaymentRequest.RequestStatus.MATCHED, pr.getStatus());
        assertNotNull(pr.getMatchedAt());
        assertEquals(BankTransaction.ProcessingStatus.MATCHED, tx.getProcessingStatus());
        assertEquals(900L, tx.getPaymentId());
        assertTrue(tx.getNotes().contains("khách nhập sai nội dung"));
        verify(feeObligationPaymentService).markPaid(10L);
        assertEquals(900L, response.getId());
    }

    @Test
    void resolveRejectsAlreadyMatchedTransactionAndAmountMismatch() {
        BankTransaction matched = unmatchedTx(BankTransaction.ProcessingStatus.MATCHED, "100");
        when(bankTransactionRepository.findById(77L)).thenReturn(Optional.of(matched));
        assertApp(HttpStatus.CONFLICT, "TRANSACTION_NOT_RESOLVABLE", () -> service.resolveBankTransaction(77L, 11L, null, 2L));

        BankTransaction invalid = unmatchedTx(BankTransaction.ProcessingStatus.INVALID, "100");
        when(bankTransactionRepository.findById(78L)).thenReturn(Optional.of(invalid));
        PaymentRequest pr = pendingRequest(11L, 10L, null, "493500", "BMF10ABCDEF");
        when(paymentRequestRepository.findById(11L)).thenReturn(Optional.of(pr));
        assertApp(HttpStatus.UNPROCESSABLE_ENTITY, "INVALID_PAYMENT_AMOUNT", () -> service.resolveBankTransaction(78L, 11L, null, 2L));
        verify(paymentRepository, never()).saveAndFlush(any());
    }

    // ---------- tra cứu ----------

    @Test
    void residentSeesOnlyOwnApartmentPayments() {
        when(apartmentQueryService.getCurrentApartmentForAccount(7L)).thenReturn(new ResidentApartmentScope(7L, 107L, 5L));
        Payment mine = new Payment();
        mine.setId(1L);
        mine.setApartmentId(5L);
        mine.setAmount(new BigDecimal("100"));
        mine.setPaymentMethod(Payment.PaymentMethod.CASH);
        mine.setPaymentStatus(Payment.PaymentStatus.CONFIRMED);
        mine.setPaymentSource(Payment.PaymentSource.MANUAL);
        Payment other = new Payment();
        other.setId(2L);
        other.setApartmentId(6L);
        when(paymentRepository.findByObligationIdOrderByPaidAtDesc(10L)).thenReturn(List.of(mine, other));

        List<PaymentResponse> result = service.getAllPayments(user(7, "RESIDENT"), null, 10L, null);

        assertEquals(1, result.size());
        assertEquals(1L, result.getFirst().getId());
    }

    @Test
    void residentSeesFeePaymentsOfOwnHouseholdOnly() {
        when(apartmentQueryService.getCurrentApartmentForAccount(7L)).thenReturn(new ResidentApartmentScope(7L, 107L, 5L));
        FeeObligationDto own = new FeeObligationDto();
        own.setId(10L);
        when(feeObligationQueryService.getObligationsForViewer(any(), isNull(), isNull())).thenReturn(List.of(own));
        Payment ownFee = new Payment();
        ownFee.setId(1L);
        ownFee.setObligationId(10L);
        ownFee.setApartmentId(5L);
        ownFee.setAmount(new BigDecimal("100"));
        ownFee.setPaymentMethod(Payment.PaymentMethod.CASH);
        ownFee.setPaymentStatus(Payment.PaymentStatus.CONFIRMED);
        ownFee.setPaymentSource(Payment.PaymentSource.MANUAL);
        Payment otherHouseholdFee = new Payment();
        otherHouseholdFee.setId(2L);
        otherHouseholdFee.setObligationId(11L);
        otherHouseholdFee.setApartmentId(5L);
        when(paymentRepository.findAllByOrderByPaidAtDesc()).thenReturn(List.of(ownFee, otherHouseholdFee));

        List<PaymentResponse> result = service.getAllPayments(user(7, "RESIDENT"), null, null, null);

        assertEquals(1, result.size());
        assertEquals(1L, result.getFirst().getId());
    }

    @Test
    void staffCanFilterFeePaymentHistoryByHousehold() {
        FeeObligationDto ofHousehold = new FeeObligationDto();
        ofHousehold.setId(10L);
        ofHousehold.setHouseholdId(7L);
        FeeObligationDto ofOther = new FeeObligationDto();
        ofOther.setId(11L);
        ofOther.setHouseholdId(8L);
        when(feeObligationQueryService.getObligationsForViewer(any(), isNull(), isNull()))
                .thenReturn(List.of(ofHousehold, ofOther));
        Payment mine = new Payment();
        mine.setId(1L);
        mine.setObligationId(10L);
        mine.setApartmentId(5L);
        mine.setAmount(new BigDecimal("100"));
        mine.setPaymentMethod(Payment.PaymentMethod.CASH);
        mine.setPaymentStatus(Payment.PaymentStatus.CONFIRMED);
        mine.setPaymentSource(Payment.PaymentSource.MANUAL);
        Payment other = new Payment();
        other.setId(2L);
        other.setObligationId(11L);
        other.setApartmentId(5L);
        Payment donation = new Payment();
        donation.setId(3L);
        donation.setDonationCampaignId(1L);
        donation.setApartmentId(5L);
        when(paymentRepository.findAllByOrderByPaidAtDesc()).thenReturn(List.of(mine, other, donation));

        List<PaymentResponse> result = service.getAllPayments(user(2, "NV"), null, 7L, null, null);

        assertEquals(1, result.size());
        assertEquals(1L, result.getFirst().getId());
    }

    @Test
    void missingPaymentIsNotFound() {
        when(paymentRepository.findById(404L)).thenReturn(Optional.empty());
        assertApp(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", () -> service.getPaymentById(user(2, "NV"), 404L));
    }

    @Test
    void referencesAreAlphanumericAndUnique() {
        String a = PaymentServiceImpl.newReference('F', 123L);
        String b = PaymentServiceImpl.newReference('F', 123L);
        assertTrue(a.matches("BMF123[A-Z0-9]{6}"));
        assertNotEquals(a, b);
        assertEquals("BMF10ABCDEF", PaymentServiceImpl.normalize("bmf10-abc def"));
    }

    // ---------- cấu hình SePay thật ----------

    @Test
    void qrCarriesConfiguredBankAccount() {
        when(feeObligationQueryService.getPayableObligation(10L)).thenReturn(obligation(10, 5, "493500"));
        when(paymentRequestRepository.findByObligationIdAndStatus(10L, PaymentRequest.RequestStatus.PENDING)).thenReturn(Optional.empty());

        PaymentRequestResponse response = service.createFeePaymentRequest(10L, user(2, "NV"));

        assertEquals("TESTBANK", response.getBankId());
        assertEquals(ACCOUNT, response.getAccountNumber());
        assertEquals("TEST NAME", response.getAccountName());
        assertTrue(response.getQrCodeUrl().startsWith("https://img.vietqr.io/image/TESTBANK-" + ACCOUNT + "-"));
    }

    @Test
    void qrIsRefusedWhenReceivingAccountIsNotConfigured() {
        ReflectionTestUtils.setField(service, "bankAccountNumber", " ");

        assertApp(HttpStatus.SERVICE_UNAVAILABLE, "SEPAY_NOT_CONFIGURED", () -> service.createFeePaymentRequest(10L, user(2, "NV")));
        verify(paymentRequestRepository, never()).save(any());
    }

    @Test
    void webhookToVirtualAccountMatchesWhenSubAccountIsConfigured() {
        // Ngân hàng dùng tài khoản ảo (VA): SePay gửi tài khoản chính ở accountNumber, VA ở subAccount.
        PaymentRequest pr = pendingRequest(11L, 10L, null, "493500", "BMF10ABCDEF");
        when(paymentRequestRepository.findByStatus(PaymentRequest.RequestStatus.PENDING)).thenReturn(List.of(pr));
        SepayWebhookPayload payload = webhook(1002, "493500", "BMF10ABCDEF");
        payload.setAccountNumber("MAIN-ACCOUNT");
        payload.setSubAccount(ACCOUNT);

        service.processWebhook(payload);

        assertEquals(PaymentRequest.RequestStatus.MATCHED, pr.getStatus());
        verify(feeObligationPaymentService).markPaid(10L);
    }
}
