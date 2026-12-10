package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.FeeObligationDto;
import com.bluemoon.dto.fee.PayableObligationSnapshot;
import com.bluemoon.dto.payment.BankTransactionResponse;
import com.bluemoon.dto.payment.CreateDonationPaymentRequestDto;
import com.bluemoon.dto.payment.ManualPaymentRequest;
import com.bluemoon.dto.payment.PaymentRequestResponse;
import com.bluemoon.dto.payment.PaymentResponse;
import com.bluemoon.dto.payment.SepayWebhookPayload;
import com.bluemoon.dto.response.BillableApartmentSnapshot;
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
import com.bluemoon.service.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * F06 — thu tiền thủ công, QR (PaymentRequest), webhook SePay và đối soát.
 * Quy tắc DB cần giữ (schema revised_5): Payment QR phải có payment_request_id; PaymentRequest MATCHED phải có matched_at;
 * BankTransaction MATCHED phải có payment_id (và chỉ khi MATCHED); Payment MANUAL phải có recorded_by.
 */
@Service
public class PaymentServiceImpl implements PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentServiceImpl.class);
    private static final String REF_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int REF_RANDOM_LENGTH = 6;
    private static final DateTimeFormatter SEPAY_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final PaymentRepository paymentRepository;
    private final PaymentRequestRepository paymentRequestRepository;
    private final BankTransactionRepository bankTransactionRepository;
    private final DonationCampaignRepository donationCampaignRepository;
    private final FeeObligationQueryService feeObligationQueryService;
    private final FeeObligationPaymentService feeObligationPaymentService;
    private final ApartmentQueryService apartmentQueryService;

    @Value("${sepay.bank.id:MBBank}")
    private String bankId;
    @Value("${sepay.bank.account-number:}")
    private String bankAccountNumber;
    @Value("${sepay.bank.account-name:}")
    private String bankAccountName;
    @Value("${sepay.qr.timeout-minutes:30}")
    private long qrTimeoutMinutes;

    public PaymentServiceImpl(PaymentRepository paymentRepository,
                              PaymentRequestRepository paymentRequestRepository,
                              BankTransactionRepository bankTransactionRepository,
                              DonationCampaignRepository donationCampaignRepository,
                              FeeObligationQueryService feeObligationQueryService,
                              FeeObligationPaymentService feeObligationPaymentService,
                              ApartmentQueryService apartmentQueryService) {
        this.paymentRepository = paymentRepository;
        this.paymentRequestRepository = paymentRequestRepository;
        this.bankTransactionRepository = bankTransactionRepository;
        this.donationCampaignRepository = donationCampaignRepository;
        this.feeObligationQueryService = feeObligationQueryService;
        this.feeObligationPaymentService = feeObligationPaymentService;
        this.apartmentQueryService = apartmentQueryService;
    }

    // ==================== 1. Thu thủ công ====================

    @Override
    @Transactional
    public PaymentResponse recordManualPayment(Long obligationId, ManualPaymentRequest request, Long recordedByAccountId) {
        requireAccount(recordedByAccountId);
        PayableObligationSnapshot obligation = feeObligationQueryService.getPayableObligation(obligationId);

        if (request.getAmount() == null || request.getAmount().compareTo(obligation.getAmountDue()) != 0) {
            throw new AppException("INVALID_PAYMENT_AMOUNT",
                    "Số tiền thanh toán phải bằng đúng số tiền nghĩa vụ (" + obligation.getAmountDue().toPlainString() + ")",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        Payment.PaymentMethod method = parseManualMethod(request.getMethod());

        Payment payment = new Payment();
        payment.setObligationId(obligation.getObligationId());
        payment.setApartmentId(obligation.getApartmentId());
        payment.setPayerPersonId(request.getPayerPersonId());
        payment.setAmount(request.getAmount());
        payment.setPaymentMethod(method);
        payment.setPaymentStatus(Payment.PaymentStatus.CONFIRMED);
        payment.setPaymentSource(Payment.PaymentSource.MANUAL);
        payment.setPaidAt(paidAtOrNow(request.getPaidAt()));
        payment.setRecordedByAccountId(recordedByAccountId);
        Payment saved = saveConfirmedPayment(payment);

        feeObligationPaymentService.markPaid(obligation.getObligationId());

        // QR còn chờ của nghĩa vụ này không còn dùng được: hủy để cư dân không chuyển trùng tiền.
        paymentRequestRepository.findByObligationIdAndStatus(obligationId, PaymentRequest.RequestStatus.PENDING)
                .ifPresent(pr -> {
                    pr.setStatus(PaymentRequest.RequestStatus.CANCELLED);
                    paymentRequestRepository.save(pr);
                });
        return toResponse(saved, new Lookups());
    }

    @Override
    @Transactional
    public PaymentResponse recordManualDonationPayment(Long donationCampaignId, ManualPaymentRequest request, Long recordedByAccountId) {
        requireAccount(recordedByAccountId);
        DonationCampaign campaign = requireActiveDonation(donationCampaignId);
        if (request.getApartmentId() == null) {
            throw new AppException("APARTMENT_REQUIRED", "Cần chọn căn hộ thực hiện đóng góp", HttpStatus.BAD_REQUEST);
        }
        apartmentQueryService.getActiveApartment(String.valueOf(request.getApartmentId()));
        requireWholeVnd(request.getAmount(), "INVALID_DONATION_AMOUNT");
        Payment.PaymentMethod method = parseManualMethod(request.getMethod());

        Payment payment = new Payment();
        payment.setDonationCampaignId(campaign.getId());
        payment.setApartmentId(request.getApartmentId());
        payment.setPayerPersonId(request.getPayerPersonId());
        payment.setAmount(request.getAmount());
        payment.setPaymentMethod(method);
        payment.setPaymentStatus(Payment.PaymentStatus.CONFIRMED);
        payment.setPaymentSource(Payment.PaymentSource.MANUAL);
        payment.setPaidAt(paidAtOrNow(request.getPaidAt()));
        payment.setRecordedByAccountId(recordedByAccountId);
        return toResponse(saveConfirmedPayment(payment), new Lookups());
    }

    // ==================== 2. Tra cứu / đảo thanh toán ====================

    @Override
    @Transactional(readOnly = true)
    public List<PaymentResponse> getAllPayments(UserPrincipal viewer, Long apartmentId, Long householdId,
                                                Long obligationId, Long donationCampaignId) {
        boolean resident = isResident(viewer);
        if (resident && residentApartmentId(viewer) == null) {
            return List.of();
        }

        List<Payment> payments;
        if (obligationId != null) {
            payments = paymentRepository.findByObligationIdOrderByPaidAtDesc(obligationId);
        } else if (donationCampaignId != null) {
            payments = paymentRepository.findByDonationCampaignIdOrderByPaidAtDesc(donationCampaignId);
        } else if (!resident && apartmentId != null) {
            payments = paymentRepository.findByApartmentIdOrderByPaidAtDesc(apartmentId);
        } else {
            payments = paymentRepository.findAllByOrderByPaidAtDesc();
        }
        if (resident) {
            // Lịch sử của cư dân tính theo hộ: phí bắt buộc của hộ mình, đóng góp của căn hộ mình đang ở.
            Set<Long> ownObligations = residentObligationIds(viewer);
            Long ownApartment = residentApartmentId(viewer);
            payments = payments.stream().filter(p -> residentCanSee(p, ownObligations, ownApartment)).toList();
        } else {
            if (apartmentId != null) {
                payments = payments.stream().filter(p -> apartmentId.equals(p.getApartmentId())).toList();
            }
            if (householdId != null) {
                // Công nợ thuộc hộ gia đình: chỉ lấy các khoản phí bắt buộc của hộ này (đóng góp không thuộc hộ nào)
                Set<Long> householdObligations = feeObligationQueryService.getObligationsForViewer(viewer, null, null).stream()
                        .filter(o -> householdId.equals(o.getHouseholdId()))
                        .map(FeeObligationDto::getId)
                        .collect(Collectors.toSet());
                payments = payments.stream()
                        .filter(p -> p.getObligationId() != null && householdObligations.contains(p.getObligationId()))
                        .toList();
            }
        }
        Lookups lookups = new Lookups();
        return payments.stream().map(p -> toResponse(p, lookups)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentById(UserPrincipal viewer, Long id) {
        Payment payment = findPayment(id);
        if (isResident(viewer)
                && !residentCanSee(payment, residentObligationIds(viewer), residentApartmentId(viewer))) {
            throw scopeForbidden();
        }
        return toResponse(payment, new Lookups());
    }

    @Override
    @Transactional
    public PaymentResponse reversePayment(Long paymentId, String reason, Long reversedByAccountId) {
        requireAccount(reversedByAccountId);
        if (reason == null || reason.isBlank()) {
            throw new AppException("REVERSAL_REASON_REQUIRED", "Cần nhập lý do đảo thanh toán", HttpStatus.BAD_REQUEST);
        }
        Payment payment = findPayment(paymentId);
        if (payment.getPaymentStatus() == Payment.PaymentStatus.REVERSED) {
            throw new AppException("PAYMENT_ALREADY_REVERSED", "Thanh toán này đã được đảo trước đó", HttpStatus.CONFLICT);
        }
        payment.setPaymentStatus(Payment.PaymentStatus.REVERSED);
        payment.setReversalReason(reason.trim());
        payment.setReversedByAccountId(reversedByAccountId);
        payment.setReversedAt(LocalDateTime.now());
        Payment saved = paymentRepository.saveAndFlush(payment);

        if (saved.getObligationId() != null) {
            feeObligationPaymentService.recalculateAfterReversal(saved.getObligationId());
        }
        return toResponse(saved, new Lookups());
    }

    // ==================== 3. QR / PaymentRequest ====================

    @Override
    @Transactional
    public PaymentRequestResponse createFeePaymentRequest(Long obligationId, UserPrincipal viewer) {
        requireBankConfigured();
        PayableObligationSnapshot obligation = feeObligationQueryService.getPayableObligation(obligationId);
        assertApartmentAccess(viewer, obligation.getApartmentId());
        assertHouseholdAccess(viewer, obligation.getHouseholdId());

        Optional<PaymentRequest> existing = paymentRequestRepository.findByObligationIdAndStatus(obligationId, PaymentRequest.RequestStatus.PENDING);
        if (existing.isPresent()) {
            PaymentRequest pr = existing.get();
            if (pr.getExpiresAt().isAfter(LocalDateTime.now())) {
                return toRequestResponse(pr, new Lookups());
            }
            pr.setStatus(PaymentRequest.RequestStatus.EXPIRED);
            // flush trước để slot "1 QR PENDING / nghĩa vụ" được giải phóng trước khi chèn QR mới
            paymentRequestRepository.saveAndFlush(pr);
        }

        PaymentRequest pr = new PaymentRequest();
        pr.setObligationId(obligationId);
        pr.setApartmentId(obligation.getApartmentId());
        pr.setCreatedByAccountId(viewer.getAccountId());
        pr.setAmount(obligation.getAmountDue());
        pr.setPaymentReference(newReference('F', obligationId));
        pr.setStatus(PaymentRequest.RequestStatus.PENDING);
        pr.setExpiresAt(LocalDateTime.now().plusMinutes(qrTimeoutMinutes));
        return toRequestResponse(paymentRequestRepository.save(pr), new Lookups());
    }

    @Override
    @Transactional
    public PaymentRequestResponse createDonationPaymentRequest(Long donationCampaignId, CreateDonationPaymentRequestDto request, UserPrincipal viewer) {
        requireBankConfigured();
        DonationCampaign campaign = requireActiveDonation(donationCampaignId);
        requireWholeVnd(request.getAmount(), "INVALID_DONATION_AMOUNT");

        Long apartmentId;
        if (isResident(viewer)) {
            apartmentId = residentApartmentId(viewer);
            if (apartmentId == null || (request.getApartmentId() != null && !request.getApartmentId().equals(apartmentId))) {
                throw scopeForbidden();
            }
        } else {
            if (request.getApartmentId() == null) {
                throw new AppException("APARTMENT_REQUIRED", "Cần chọn căn hộ thực hiện đóng góp", HttpStatus.BAD_REQUEST);
            }
            apartmentId = request.getApartmentId();
            apartmentQueryService.getActiveApartment(String.valueOf(apartmentId));
        }

        PaymentRequest pr = new PaymentRequest();
        pr.setDonationCampaignId(campaign.getId());
        pr.setApartmentId(apartmentId);
        pr.setCreatedByAccountId(viewer.getAccountId());
        pr.setAmount(request.getAmount());
        pr.setPaymentReference(newReference('D', campaign.getId()));
        pr.setStatus(PaymentRequest.RequestStatus.PENDING);
        pr.setExpiresAt(LocalDateTime.now().plusMinutes(qrTimeoutMinutes));
        return toRequestResponse(paymentRequestRepository.save(pr), new Lookups());
    }

    @Override
    @Transactional
    public PaymentRequestResponse getPaymentRequestById(Long id, UserPrincipal viewer) {
        PaymentRequest pr = findRequest(id);
        assertRequestAccess(viewer, pr);
        expireIfNeeded(pr);
        return toRequestResponse(pr, new Lookups());
    }

    @Override
    @Transactional
    public PaymentRequestResponse cancelPaymentRequest(Long id, UserPrincipal viewer) {
        PaymentRequest pr = findRequest(id);
        assertRequestAccess(viewer, pr);
        expireIfNeeded(pr);
        if (pr.getStatus() != PaymentRequest.RequestStatus.PENDING) {
            throw new AppException("INVALID_REQUEST_STATUS", "Chỉ có thể hủy yêu cầu đang ở trạng thái PENDING", HttpStatus.CONFLICT);
        }
        pr.setStatus(PaymentRequest.RequestStatus.CANCELLED);
        return toRequestResponse(paymentRequestRepository.save(pr), new Lookups());
    }

    // ==================== 4. Webhook SePay & đối soát ====================

    @Override
    @Transactional
    public void processWebhook(SepayWebhookPayload payload) {
        if (payload == null || payload.getId() == null) {
            throw new AppException("INVALID_WEBHOOK_PAYLOAD", "Webhook thiếu mã giao dịch", HttpStatus.BAD_REQUEST);
        }
        ingest(String.valueOf(payload.getId()), payload);
    }

    /** Lưu giao dịch ngân hàng (idempotent theo mã giao dịch) rồi đối soát. */
    private void ingest(String externalId, SepayWebhookPayload payload) {
        if (bankTransactionRepository.existsByExternalTransactionId(externalId)) {
            log.info("Giao dịch SePay {} đã xử lý, bỏ qua (idempotent)", externalId);
            return;
        }
        // Bảng BankTransaction có CHECK amount > 0 nên không lưu được giao dịch số tiền rỗng/âm.
        if (payload.getTransferAmount() == null || payload.getTransferAmount().signum() <= 0) {
            throw new AppException("INVALID_PAYMENT_AMOUNT", "Số tiền giao dịch phải lớn hơn 0", HttpStatus.BAD_REQUEST);
        }

        BankTransaction tx = new BankTransaction();
        tx.setExternalTransactionId(externalId);
        tx.setGateway(BankTransaction.Gateway.SEPAY);
        tx.setAccountNumber(receivingAccount(payload));
        tx.setAmount(payload.getTransferAmount());
        tx.setDirection("in".equalsIgnoreCase(payload.getTransferType()) ? BankTransaction.Direction.IN : BankTransaction.Direction.OUT);
        tx.setContent(truncate(payload.getContent(), 255));
        tx.setTransactionDate(parseTransactionDate(payload.getTransactionDate()));
        tx.setRawPayload(jsonMapper.writeValueAsString(payload));
        tx.setProcessingStatus(BankTransaction.ProcessingStatus.RECEIVED);
        tx.setNotes("Đã tiếp nhận từ SePay");
        BankTransaction saved = bankTransactionRepository.saveAndFlush(tx);

        reconcile(saved);
    }

    /** Đối soát một giao dịch vừa lưu (RECEIVED). Mọi nhánh đều để lại BankTransaction ở trạng thái cuối. */
    private void reconcile(BankTransaction tx) {
        if (tx.getDirection() != BankTransaction.Direction.IN) {
            finish(tx, BankTransaction.ProcessingStatus.INVALID, "Không phải giao dịch tiền vào");
            return;
        }
        String expectedAccount = expectedAccount();
        if (expectedAccount.isBlank() || !expectedAccount.equals(tx.getAccountNumber())) {
            finish(tx, BankTransaction.ProcessingStatus.INVALID, "Sai tài khoản nhận (" + tx.getAccountNumber() + ")");
            return;
        }

        String normalized = normalize(tx.getContent());
        List<PaymentRequest> candidates = paymentRequestRepository.findByStatus(PaymentRequest.RequestStatus.PENDING).stream()
                .filter(pr -> normalized.contains(pr.getPaymentReference()))
                .toList();
        if (candidates.isEmpty()) {
            finish(tx, BankTransaction.ProcessingStatus.UNMATCHED, "Không tìm thấy mã tham chiếu thanh toán đang chờ trong nội dung chuyển khoản");
            return;
        }
        if (candidates.size() > 1) {
            finish(tx, BankTransaction.ProcessingStatus.UNMATCHED, "Nội dung khớp nhiều yêu cầu thanh toán, cần xử lý thủ công");
            return;
        }

        PaymentRequest pr = candidates.getFirst();
        if (!pr.getExpiresAt().isAfter(LocalDateTime.now())) {
            pr.setStatus(PaymentRequest.RequestStatus.EXPIRED);
            paymentRequestRepository.save(pr);
            finish(tx, BankTransaction.ProcessingStatus.INVALID, "Yêu cầu " + pr.getPaymentReference() + " đã hết hạn khi nhận tiền");
            return;
        }
        if (tx.getAmount().compareTo(pr.getAmount()) != 0) {
            finish(tx, BankTransaction.ProcessingStatus.INVALID,
                    "Số tiền chuyển (" + tx.getAmount().toPlainString() + ") khác số tiền yêu cầu (" + pr.getAmount().toPlainString() + ")");
            return;
        }
        String blocker = targetBlocker(pr);
        if (blocker != null) {
            finish(tx, BankTransaction.ProcessingStatus.INVALID, blocker);
            return;
        }

        Payment payment = new Payment();
        payment.setObligationId(pr.getObligationId());
        payment.setDonationCampaignId(pr.getDonationCampaignId());
        payment.setApartmentId(pr.getApartmentId());
        payment.setPaymentRequestId(pr.getId());
        payment.setAmount(tx.getAmount());
        payment.setPaymentMethod(Payment.PaymentMethod.QR);
        payment.setPaymentStatus(Payment.PaymentStatus.CONFIRMED);
        payment.setPaymentSource(Payment.PaymentSource.AUTOMATIC);
        payment.setPaidAt(tx.getTransactionDate());
        Payment savedPayment = saveConfirmedPayment(payment);
        markMatched(pr, tx.getTransactionDate());

        if (pr.getObligationId() != null) {
            feeObligationPaymentService.markPaid(pr.getObligationId());
        }
        tx.setPaymentId(savedPayment.getId());
        finish(tx, BankTransaction.ProcessingStatus.MATCHED, "Đối soát tự động thành công (" + pr.getPaymentReference() + ")");
        log.info("Đối soát SePay {} -> payment #{}", tx.getExternalTransactionId(), savedPayment.getId());
    }

    /** BQT/NV gán thủ công giao dịch UNMATCHED/INVALID vào một yêu cầu thanh toán. */
    @Override
    @Transactional
    public PaymentResponse resolveBankTransaction(Long bankTransactionId, Long paymentRequestId, String note, Long resolvedByAccountId) {
        requireAccount(resolvedByAccountId);
        BankTransaction tx = bankTransactionRepository.findById(bankTransactionId)
                .orElseThrow(() -> new AppException("TRANSACTION_NOT_FOUND", "Không tìm thấy giao dịch ngân hàng", HttpStatus.NOT_FOUND));
        if (tx.getProcessingStatus() != BankTransaction.ProcessingStatus.UNMATCHED
                && tx.getProcessingStatus() != BankTransaction.ProcessingStatus.INVALID) {
            throw new AppException("TRANSACTION_NOT_RESOLVABLE", "Chỉ xử lý được giao dịch UNMATCHED hoặc INVALID", HttpStatus.CONFLICT);
        }
        if (tx.getDirection() != BankTransaction.Direction.IN) {
            throw new AppException("TRANSACTION_NOT_INBOUND", "Chỉ gán được giao dịch tiền vào", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        PaymentRequest pr = findRequest(paymentRequestId);
        if (pr.getStatus() != PaymentRequest.RequestStatus.PENDING && pr.getStatus() != PaymentRequest.RequestStatus.EXPIRED) {
            throw new AppException("INVALID_REQUEST_STATUS", "Yêu cầu thanh toán phải ở trạng thái PENDING hoặc EXPIRED", HttpStatus.CONFLICT);
        }
        if (tx.getAmount().compareTo(pr.getAmount()) != 0) {
            throw new AppException("INVALID_PAYMENT_AMOUNT", "Số tiền giao dịch không khớp số tiền yêu cầu", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        String blocker = targetBlocker(pr);
        if (blocker != null) {
            throw new AppException("TARGET_NOT_PAYABLE", blocker, HttpStatus.CONFLICT);
        }

        Payment payment = new Payment();
        payment.setObligationId(pr.getObligationId());
        payment.setDonationCampaignId(pr.getDonationCampaignId());
        payment.setApartmentId(pr.getApartmentId());
        payment.setPaymentRequestId(pr.getId());
        payment.setAmount(tx.getAmount());
        payment.setPaymentMethod(Payment.PaymentMethod.QR);
        payment.setPaymentStatus(Payment.PaymentStatus.CONFIRMED);
        payment.setPaymentSource(Payment.PaymentSource.MANUAL); // do người xử lý xác nhận
        payment.setPaidAt(tx.getTransactionDate());
        payment.setRecordedByAccountId(resolvedByAccountId);
        Payment saved = saveConfirmedPayment(payment);
        markMatched(pr, tx.getTransactionDate());
        if (pr.getObligationId() != null) {
            feeObligationPaymentService.markPaid(pr.getObligationId());
        }

        tx.setPaymentId(saved.getId());
        String extra = note == null || note.isBlank() ? "" : " Ghi chú: " + note.trim();
        finish(tx, BankTransaction.ProcessingStatus.MATCHED, "Đã xử lý thủ công bởi tài khoản #" + resolvedByAccountId + "." + extra);
        return toResponse(saved, new Lookups());
    }

    @Override
    @Transactional(readOnly = true)
    public List<BankTransactionResponse> getAllBankTransactions(String status) {
        List<BankTransaction> list;
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            list = bankTransactionRepository.findAllByOrderByTransactionDateDesc();
        } else {
            BankTransaction.ProcessingStatus ps;
            try {
                ps = BankTransaction.ProcessingStatus.valueOf(status.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new AppException("INVALID_STATUS_FILTER", "Trạng thái không hợp lệ: " + status, HttpStatus.BAD_REQUEST);
            }
            list = bankTransactionRepository.findByProcessingStatusOrderByTransactionDateDesc(ps);
        }
        return list.stream().map(this::toBankResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public BankTransactionResponse getBankTransactionById(Long id) {
        return bankTransactionRepository.findById(id).map(this::toBankResponse)
                .orElseThrow(() -> new AppException("TRANSACTION_NOT_FOUND", "Không tìm thấy giao dịch ngân hàng", HttpStatus.NOT_FOUND));
    }

    // ==================== Helpers ====================

    /** Lý do mục tiêu của yêu cầu không còn nhận tiền được, hoặc null nếu hợp lệ. */
    private String targetBlocker(PaymentRequest pr) {
        if (pr.getObligationId() != null) {
            try {
                feeObligationQueryService.getPayableObligation(pr.getObligationId());
            } catch (AppException e) {
                return "Nghĩa vụ phí không còn thu được: " + e.getMessage();
            }
            return null;
        }
        return donationCampaignRepository.findById(pr.getDonationCampaignId())
                .filter(c -> c.getStatus() == DonationCampaign.DonationStatus.ACTIVE)
                .isPresent() ? null : "Đợt đóng góp không còn nhận tiền";
    }

    private void markMatched(PaymentRequest pr, LocalDateTime at) {
        pr.setStatus(PaymentRequest.RequestStatus.MATCHED);
        pr.setMatchedAt(at);
        paymentRequestRepository.save(pr);
    }

    private void finish(BankTransaction tx, BankTransaction.ProcessingStatus status, String note) {
        tx.setProcessingStatus(status);
        tx.setNotes(note);
        bankTransactionRepository.save(tx);
    }

    /** Lưu payment CONFIRMED; unique index "1 payment CONFIRMED / nghĩa vụ" chặn thu trùng khi 2 request chạy song song. */
    private Payment saveConfirmedPayment(Payment payment) {
        try {
            return paymentRepository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException e) {
            throw new AppException("OBLIGATION_ALREADY_PAID", "Nghĩa vụ phí này đã được thanh toán", HttpStatus.CONFLICT);
        }
    }

    private void expireIfNeeded(PaymentRequest pr) {
        if (pr.getStatus() == PaymentRequest.RequestStatus.PENDING && !pr.getExpiresAt().isAfter(LocalDateTime.now())) {
            pr.setStatus(PaymentRequest.RequestStatus.EXPIRED);
            paymentRequestRepository.save(pr);
        }
    }

    private DonationCampaign requireActiveDonation(Long id) {
        DonationCampaign campaign = donationCampaignRepository.findById(id)
                .orElseThrow(() -> new AppException("CAMPAIGN_NOT_FOUND", "Không tìm thấy đợt đóng góp", HttpStatus.NOT_FOUND));
        if (campaign.getStatus() != DonationCampaign.DonationStatus.ACTIVE) {
            throw new AppException("CAMPAIGN_CLOSED", "Đợt đóng góp không ở trạng thái đang nhận", HttpStatus.CONFLICT);
        }
        return campaign;
    }

    private Payment findPayment(Long id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> new AppException("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch thanh toán", HttpStatus.NOT_FOUND));
    }

    private PaymentRequest findRequest(Long id) {
        return paymentRequestRepository.findById(id)
                .orElseThrow(() -> new AppException("PAYMENT_REQUEST_NOT_FOUND", "Không tìm thấy yêu cầu thanh toán", HttpStatus.NOT_FOUND));
    }

    private static void requireAccount(Long accountId) {
        if (accountId == null) {
            throw new AppException("UNAUTHENTICATED", "Thiếu thông tin tài khoản thực hiện", HttpStatus.UNAUTHORIZED);
        }
    }

    private static boolean isResident(UserPrincipal viewer) {
        return viewer != null && "RESIDENT".equalsIgnoreCase(viewer.getRole());
    }

    private Long residentApartmentId(UserPrincipal viewer) {
        ResidentApartmentScope scope = apartmentQueryService.getCurrentApartmentForAccount(viewer.getAccountId());
        return scope == null ? null : scope.getApartmentId();
    }

    /** Id các khoản phí thuộc hộ gia đình hiện tại của cư dân (đã lọc theo hộ ở tầng nghĩa vụ phí). */
    private Set<Long> residentObligationIds(UserPrincipal viewer) {
        return feeObligationQueryService.getObligationsForViewer(viewer, null, null).stream()
                .map(FeeObligationDto::getId)
                .collect(Collectors.toSet());
    }

    private static boolean residentCanSee(Payment p, Set<Long> ownObligations, Long ownApartment) {
        if (p.getObligationId() != null) {
            return ownObligations.contains(p.getObligationId());
        }
        return Objects.equals(ownApartment, p.getApartmentId());
    }

    /**
     * Quyền xem/hủy yêu cầu QR: QR phí thuộc hộ gia đình nên cư dân chỉ thao tác được với khoản phí của hộ
     * mình đang ở; QR đóng góp không thuộc hộ nào nên vẫn xét theo căn hộ.
     */
    private void assertRequestAccess(UserPrincipal viewer, PaymentRequest pr) {
        if (!isResident(viewer)) {
            return;
        }
        if (pr.getObligationId() != null) {
            if (!residentObligationIds(viewer).contains(pr.getObligationId())) {
                throw scopeForbidden();
            }
            return;
        }
        assertApartmentAccess(viewer, pr.getApartmentId());
    }

    private void assertApartmentAccess(UserPrincipal viewer, Long apartmentId) {
        if (isResident(viewer) && !Objects.equals(residentApartmentId(viewer), apartmentId)) {
            throw scopeForbidden();
        }
    }

    /** Công nợ thuộc hộ gia đình: cư dân chỉ thanh toán khoản phí của hộ mình đang ở. */
    private void assertHouseholdAccess(UserPrincipal viewer, Long householdId) {
        if (!isResident(viewer) || householdId == null) {
            return;
        }
        ResidentApartmentScope scope = apartmentQueryService.getCurrentApartmentForAccount(viewer.getAccountId());
        if (scope == null || !Objects.equals(scope.getHouseholdId(), householdId)) {
            throw scopeForbidden();
        }
    }

    private static AppException scopeForbidden() {
        return new AppException("RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                "Cư dân chỉ được thao tác với căn hộ hiện tại của mình", HttpStatus.FORBIDDEN);
    }

    private static void requireWholeVnd(BigDecimal amount, String code) {
        if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 0) {
            throw new AppException(code, "Số tiền phải là số nguyên VND lớn hơn 0", HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }

    private static Payment.PaymentMethod parseManualMethod(String method) {
        if ("CASH".equalsIgnoreCase(method)) {
            return Payment.PaymentMethod.CASH;
        }
        if ("BANK_TRANSFER".equalsIgnoreCase(method)) {
            return Payment.PaymentMethod.BANK_TRANSFER;
        }
        throw new AppException("INVALID_PAYMENT_METHOD", "Phương thức thu thủ công chỉ nhận CASH hoặc BANK_TRANSFER", HttpStatus.BAD_REQUEST);
    }

    private static LocalDateTime paidAtOrNow(LocalDateTime paidAt) {
        LocalDateTime now = LocalDateTime.now();
        if (paidAt == null) {
            return now;
        }
        if (paidAt.isAfter(now.plusMinutes(5))) {
            throw new AppException("INVALID_PAID_AT", "Thời điểm thanh toán không được ở tương lai", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return paidAt;
    }

    /** Mã tham chiếu chỉ gồm chữ + số (ngân hàng thường bỏ ký tự đặc biệt trong nội dung chuyển khoản). */
    static String newReference(char kind, Long id) {
        StringBuilder sb = new StringBuilder("BM").append(kind).append(id);
        for (int i = 0; i < REF_RANDOM_LENGTH; i++) {
            sb.append(REF_ALPHABET.charAt(RANDOM.nextInt(REF_ALPHABET.length())));
        }
        return sb.toString();
    }

    static String normalize(String content) {
        return content == null ? "" : content.toUpperCase().replaceAll("[^A-Z0-9]", "");
    }

    private static String truncate(String s, int max) {
        return s == null ? null : (s.length() > max ? s.substring(0, max) : s);
    }

    private static LocalDateTime parseTransactionDate(String value) {
        if (value == null || value.isBlank()) {
            return LocalDateTime.now();
        }
        try {
            return LocalDateTime.parse(value.trim(), SEPAY_TIME);
        } catch (Exception e) {
            try {
                return LocalDateTime.parse(value.trim());
            } catch (Exception ex) {
                return LocalDateTime.now();
            }
        }
    }

    private String expectedAccount() {
        return bankAccountNumber == null ? "" : bankAccountNumber.trim();
    }

    /** Tài khoản nhận tiền: SePay gửi tài khoản chính ở accountNumber và tài khoản ảo (VA) ở subAccount. Ưu tiên cái trùng cấu hình. */
    private String receivingAccount(SepayWebhookPayload payload) {
        String expected = expectedAccount();
        if (!expected.isEmpty() && expected.equals(payload.getSubAccount())) {
            return payload.getSubAccount();
        }
        return payload.getAccountNumber() != null ? payload.getAccountNumber() : "UNKNOWN";
    }

    /** Không phát hành QR khi chưa cấu hình tài khoản nhận: tiền chuyển vào sẽ không thể đối soát. */
    private void requireBankConfigured() {
        if (expectedAccount().isEmpty() || bankAccountName == null || bankAccountName.isBlank()) {
            throw new AppException("SEPAY_NOT_CONFIGURED",
                    "Chưa cấu hình tài khoản nhận tiền (SEPAY_BANK_ACCOUNT_NUMBER, SEPAY_BANK_ACCOUNT_NAME)", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private String qrUrl(BigDecimal amount, String reference) {
        return String.format("https://img.vietqr.io/image/%s-%s-compact2.png?amount=%s&addInfo=%s&accountName=%s",
                bankId, expectedAccount(), amount.toPlainString(),
                URLEncoder.encode(reference, StandardCharsets.UTF_8),
                URLEncoder.encode(bankAccountName, StandardCharsets.UTF_8));
    }

    // ----- mapping (tên căn hộ / tên đợt thu được tra theo lô, không gọi từng dòng) -----

    private class Lookups {
        private Map<Long, String> apartments;
        private Map<Long, String> obligationTitles;
        private Map<Long, String> donationTitles;

        String apartment(Long id) {
            if (apartments == null) {
                apartments = new HashMap<>();
                for (BillableApartmentSnapshot s : apartmentQueryService.findAllActiveApartments()) {
                    apartments.put(Long.valueOf(s.getApartmentId()), s.getApartmentNumber());
                }
            }
            return apartments.get(id);
        }

        String obligationTitle(Long obligationId) {
            if (obligationTitles == null) {
                obligationTitles = feeObligationQueryService.getObligationsForViewer(null, null, null).stream()
                        .filter(o -> o.getCampaignTitle() != null)
                        .collect(Collectors.toMap(FeeObligationDto::getId, FeeObligationDto::getCampaignTitle, (a, b) -> a));
            }
            return obligationTitles.get(obligationId);
        }

        String donationTitle(Long id) {
            if (donationTitles == null) {
                donationTitles = donationCampaignRepository.findAll().stream()
                        .collect(Collectors.toMap(DonationCampaign::getId, DonationCampaign::getTitle, (a, b) -> a));
            }
            return donationTitles.get(id);
        }

        String title(Long obligationId, Long donationId) {
            return obligationId != null ? obligationTitle(obligationId) : (donationId != null ? donationTitle(donationId) : null);
        }
    }

    private PaymentResponse toResponse(Payment p, Lookups l) {
        PaymentResponse r = new PaymentResponse();
        r.setId(p.getId());
        r.setObligationId(p.getObligationId());
        r.setDonationCampaignId(p.getDonationCampaignId());
        r.setPaymentRequestId(p.getPaymentRequestId());
        r.setCampaignTitle(l.title(p.getObligationId(), p.getDonationCampaignId()));
        r.setApartmentId(p.getApartmentId());
        r.setApartmentNumber(l.apartment(p.getApartmentId()));
        r.setPayerPersonId(p.getPayerPersonId());
        r.setAmount(p.getAmount());
        r.setPaymentMethod(p.getPaymentMethod().name());
        r.setPaymentStatus(p.getPaymentStatus().name());
        r.setPaymentSource(p.getPaymentSource().name());
        r.setPaidAt(p.getPaidAt());
        r.setRecordedByAccountId(p.getRecordedByAccountId());
        r.setReversalReason(p.getReversalReason());
        r.setReversedByAccountId(p.getReversedByAccountId());
        r.setReversedAt(p.getReversedAt());
        return r;
    }

    private PaymentRequestResponse toRequestResponse(PaymentRequest pr, Lookups l) {
        PaymentRequestResponse r = new PaymentRequestResponse();
        r.setId(pr.getId());
        r.setObligationId(pr.getObligationId());
        r.setDonationCampaignId(pr.getDonationCampaignId());
        r.setCampaignTitle(l.title(pr.getObligationId(), pr.getDonationCampaignId()));
        r.setApartmentId(pr.getApartmentId());
        r.setApartmentNumber(l.apartment(pr.getApartmentId()));
        r.setAmount(pr.getAmount());
        r.setPaymentReference(pr.getPaymentReference());
        r.setStatus(pr.getStatus().name());
        r.setExpiresAt(pr.getExpiresAt());
        r.setBankId(bankId);
        r.setAccountNumber(expectedAccount());
        r.setAccountName(bankAccountName);
        r.setQrCodeUrl(qrUrl(pr.getAmount(), pr.getPaymentReference()));
        r.setCreatedAt(pr.getCreatedAt());
        return r;
    }

    private BankTransactionResponse toBankResponse(BankTransaction tx) {
        BankTransactionResponse r = new BankTransactionResponse();
        r.setId(tx.getId());
        r.setExternalTransactionId(tx.getExternalTransactionId());
        r.setGateway(tx.getGateway().name());
        r.setAccountNumber(tx.getAccountNumber());
        r.setAmount(tx.getAmount());
        r.setDirection(tx.getDirection().name());
        r.setContent(tx.getContent());
        r.setTransactionDate(tx.getTransactionDate());
        r.setProcessingStatus(tx.getProcessingStatus().name());
        r.setPaymentId(tx.getPaymentId());
        r.setNotes(tx.getNotes());
        r.setCreatedAt(tx.getCreatedAt());
        return r;
    }
}
