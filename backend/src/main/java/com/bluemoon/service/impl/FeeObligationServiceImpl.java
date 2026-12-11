package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.AdjustObligationAmountRequest;
import com.bluemoon.dto.fee.FeeObligationDto;
import com.bluemoon.dto.fee.FeeObligationHistoryDto;
import com.bluemoon.dto.fee.PayableObligationSnapshot;
import com.bluemoon.dto.response.BillableApartmentSnapshot;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentApartmentScope;
import com.bluemoon.entity.Account;
import com.bluemoon.entity.CollectionCampaign;
import com.bluemoon.entity.FeeObligation;
import com.bluemoon.entity.FeeObligationHistory;
import com.bluemoon.entity.FeeType;
import com.bluemoon.entity.Payment;
import com.bluemoon.entity.PaymentRequest;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.CollectionCampaignRepository;
import com.bluemoon.repository.FeeObligationHistoryRepository;
import com.bluemoon.repository.FeeObligationRepository;
import com.bluemoon.repository.FeeTypeRepository;
import com.bluemoon.repository.PaymentRepository;
import com.bluemoon.repository.PaymentRequestRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
import com.bluemoon.service.FeeObligationPaymentService;
import com.bluemoon.service.FeeObligationQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class FeeObligationServiceImpl implements FeeObligationQueryService, FeeObligationPaymentService {

    private static final int MAX_PAGE_SIZE = 100;

    private final FeeObligationRepository feeObligationRepository;
    private final CollectionCampaignRepository collectionCampaignRepository;
    private final FeeTypeRepository feeTypeRepository;
    private final ApartmentQueryService apartmentQueryService;
    private final PaymentRepository paymentRepository;
    private final PaymentRequestRepository paymentRequestRepository;
    private final FeeObligationHistoryRepository feeObligationHistoryRepository;
    private final AccountRepository accountRepository;

    public FeeObligationServiceImpl(FeeObligationRepository feeObligationRepository,
                                    CollectionCampaignRepository collectionCampaignRepository,
                                    FeeTypeRepository feeTypeRepository,
                                    ApartmentQueryService apartmentQueryService,
                                    PaymentRepository paymentRepository,
                                    PaymentRequestRepository paymentRequestRepository,
                                    FeeObligationHistoryRepository feeObligationHistoryRepository,
                                    AccountRepository accountRepository) {
        this.feeObligationRepository = feeObligationRepository;
        this.collectionCampaignRepository = collectionCampaignRepository;
        this.feeTypeRepository = feeTypeRepository;
        this.apartmentQueryService = apartmentQueryService;
        this.paymentRepository = paymentRepository;
        this.paymentRequestRepository = paymentRequestRepository;
        this.feeObligationHistoryRepository = feeObligationHistoryRepository;
        this.accountRepository = accountRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PayableObligationSnapshot getPayableObligation(Long obligationId) {
        FeeObligation obligation = findObligationOrThrow(obligationId);

        if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.PAID) {
            throw new AppException("OBLIGATION_ALREADY_PAID", "Nghĩa vụ phí này đã được thanh toán", HttpStatus.CONFLICT);
        }
        if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.CANCELLED) {
            throw new AppException("OBLIGATION_CANCELLED", "Nghĩa vụ phí này đã bị hủy", HttpStatus.CONFLICT);
        }

        CollectionCampaign campaign = collectionCampaignRepository.findById(obligation.getCampaignId())
                .orElseThrow(() -> new AppException("CAMPAIGN_NOT_FOUND", "Không tìm thấy đợt thu phí", HttpStatus.NOT_FOUND));

        if (campaign.getStatus() == CollectionCampaign.CampaignStatus.CANCELLED) {
            throw new AppException("OBLIGATION_CANCELLED", "Đợt thu phí của nghĩa vụ này đã bị hủy", HttpStatus.CONFLICT);
        }

        PayableObligationSnapshot snapshot = new PayableObligationSnapshot(
                obligation.getId(),
                obligation.getCampaignId(),
                obligation.getApartmentId(),
                obligation.getAmountDue(),
                campaign.getDueDate(),
                effectiveStatus(obligation, campaign).name()
        );
        snapshot.setHouseholdId(obligation.getHouseholdId());
        return snapshot;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markPaid(Long obligationId) {
        FeeObligation obligation = findObligationOrThrow(obligationId);

        if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.PAID) {
            throw new AppException("OBLIGATION_ALREADY_PAID", "Nghĩa vụ phí này đã được thanh toán", HttpStatus.CONFLICT);
        }
        if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.CANCELLED) {
            throw new AppException("OBLIGATION_CANCELLED", "Nghĩa vụ phí này đã bị hủy", HttpStatus.CONFLICT);
        }

        obligation.setPaymentStatus(FeeObligation.PaymentStatus.PAID);
        feeObligationRepository.save(obligation);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markObligationAsPaid(Long obligationId, Long paymentId) {
        markPaid(obligationId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revertObligationPayment(Long obligationId) {
        recalculateAfterReversal(obligationId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeeObligation.PaymentStatus recalculateAfterReversal(Long obligationId) {
        FeeObligation obligation = findObligationOrThrow(obligationId);
        if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.CANCELLED) {
            return FeeObligation.PaymentStatus.CANCELLED;
        }

        CollectionCampaign campaign = collectionCampaignRepository.findById(obligation.getCampaignId())
                .orElse(null);

        FeeObligation.PaymentStatus storedStatus;
        if (campaign != null && campaign.getStatus() == CollectionCampaign.CampaignStatus.CANCELLED) {
            storedStatus = FeeObligation.PaymentStatus.CANCELLED;
        } else {
            // Không lưu cứng OVERDUE xuống DB (tương thích schema revised_5 / v_fee_obligation); OVERDUE được suy diễn động.
            storedStatus = FeeObligation.PaymentStatus.UNPAID;
        }

        obligation.setPaymentStatus(storedStatus);
        feeObligationRepository.save(obligation);
        return effectiveStatus(obligation, campaign);
    }

    @Override
    @Transactional(readOnly = true)
    public FeeObligationDto getObligationById(UserPrincipal viewer, Long obligationId) {
        FeeObligation obligation = findObligationOrThrow(obligationId);
        if (viewer != null && "RESIDENT".equalsIgnoreCase(viewer.getRole())) {
            ResidentApartmentScope scope = apartmentQueryService.getCurrentApartmentForAccount(viewer.getAccountId());
            // Công nợ thuộc hộ gia đình: hộ mới ở cùng căn hộ không được xem nợ của hộ cũ.
            if (scope.getHouseholdId() == null || !scope.getHouseholdId().equals(obligation.getHouseholdId())) {
                throw new AppException("RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                        "Cư dân chỉ được xem nghĩa vụ phí thuộc hộ gia đình hiện tại của mình", HttpStatus.FORBIDDEN);
            }
        }
        return mapObligations(List.of(obligation)).getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeObligationDto> getObligationsForViewer(UserPrincipal viewer, Long campaignId, Long apartmentId) {
        Long scopedApartmentId = apartmentId;
        Long scopedHouseholdId = null;
        if (viewer != null && "RESIDENT".equalsIgnoreCase(viewer.getRole())) {
            ResidentApartmentScope scope = apartmentQueryService.getCurrentApartmentForAccount(viewer.getAccountId());
            Long residentApartmentId = scope.getApartmentId();
            if (apartmentId != null && !apartmentId.equals(residentApartmentId)) {
                throw new AppException("RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                        "Cư dân chỉ được xem nghĩa vụ phí thuộc căn hộ hiện tại của mình", HttpStatus.FORBIDDEN);
            }
            if (residentApartmentId == null || scope.getHouseholdId() == null) {
                return List.of();
            }
            scopedApartmentId = null;
            scopedHouseholdId = scope.getHouseholdId();
        }

        List<FeeObligation> obligations;
        if (scopedHouseholdId != null) {
            obligations = campaignId != null
                    ? feeObligationRepository.findByCampaignIdAndHouseholdId(campaignId, scopedHouseholdId)
                            .map(List::of).orElse(List.of())
                    : feeObligationRepository.findByHouseholdId(scopedHouseholdId);
        } else if (campaignId != null && scopedApartmentId != null) {
            obligations = feeObligationRepository.findByCampaignIdAndApartmentId(campaignId, scopedApartmentId)
                    .map(List::of)
                    .orElse(List.of());
        } else if (campaignId != null) {
            obligations = feeObligationRepository.findByCampaignId(campaignId);
        } else if (scopedApartmentId != null) {
            obligations = feeObligationRepository.findByApartmentId(scopedApartmentId);
        } else {
            obligations = feeObligationRepository.findAll();
        }

        obligations = obligations.stream()
                .sorted(Comparator.comparing(FeeObligation::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        return mapObligations(obligations);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FeeObligationDto> getObligationsPageForViewer(UserPrincipal viewer,
                                                                      Long campaignId,
                                                                      Long apartmentId,
                                                                      String paymentStatus,
                                                                      int page,
                                                                      int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        FeeObligation.PaymentStatus filterStatus = parseStatusFilter(paymentStatus);
        List<FeeObligationDto> mapped = getObligationsForViewer(viewer, campaignId, apartmentId);
        if (filterStatus != null) {
            String target = filterStatus.name();
            mapped = mapped.stream()
                    .filter(dto -> target.equalsIgnoreCase(dto.getPaymentStatus()))
                    .toList();
        }

        int totalCount = mapped.size();
        int totalPages = totalCount == 0 ? 0 : (int) Math.ceil((double) totalCount / safeSize);
        int fromIndex = Math.min(safePage * safeSize, totalCount);
        int toIndex = Math.min(fromIndex + safeSize, totalCount);
        List<FeeObligationDto> slice = List.copyOf(mapped.subList(fromIndex, toIndex));

        return new PageResponse<>(slice, safePage, safeSize, totalCount, totalPages);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeeObligationDto adjustAmount(Long obligationId, AdjustObligationAmountRequest request, Long changedByAccountId) {
        FeeObligation obligation = findObligationOrThrow(obligationId);

        if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.PAID) {
            throw new AppException("OBLIGATION_ALREADY_PAID", "Nghĩa vụ phí này đã được thanh toán", HttpStatus.CONFLICT);
        }
        if (obligation.getPaymentStatus() != FeeObligation.PaymentStatus.UNPAID) {
            throw new AppException("OBLIGATION_CANCELLED", "Nghĩa vụ phí này đã bị hủy", HttpStatus.CONFLICT);
        }

        CollectionCampaign campaign = collectionCampaignRepository.findById(obligation.getCampaignId())
                .orElseThrow(() -> new AppException("CAMPAIGN_NOT_FOUND", "Không tìm thấy đợt thu phí", HttpStatus.NOT_FOUND));
        if (campaign.getStatus() == CollectionCampaign.CampaignStatus.CANCELLED
                || campaign.getStatus() == CollectionCampaign.CampaignStatus.CLOSED) {
            throw new AppException("INVALID_CAMPAIGN_STATE",
                    "Không thể điều chỉnh nghĩa vụ thuộc đợt thu đã đóng hoặc đã hủy", HttpStatus.CONFLICT);
        }

        if (paymentRepository.findFirstByObligationIdAndPaymentStatus(obligationId, Payment.PaymentStatus.CONFIRMED).isPresent()) {
            throw new AppException("OBLIGATION_ALREADY_PAID", "Nghĩa vụ phí này đã có phiếu thu được xác nhận", HttpStatus.CONFLICT);
        }
        PaymentRequest pending = paymentRequestRepository
                .findByObligationIdAndStatus(obligationId, PaymentRequest.RequestStatus.PENDING).orElse(null);
        if (pending != null) {
            if (pending.getExpiresAt().isAfter(LocalDateTime.now())) {
                throw new AppException("PENDING_PAYMENT_REQUEST_EXISTS",
                        "Nghĩa vụ phí đang có yêu cầu thanh toán QR chờ xử lý, cần hủy yêu cầu đó trước khi điều chỉnh số tiền",
                        HttpStatus.CONFLICT);
            }
            // QR quá hạn nhưng chưa ai đổi trạng thái: đánh dấu EXPIRED như khi tạo QR mới (PaymentServiceImpl).
            pending.setStatus(PaymentRequest.RequestStatus.EXPIRED);
            paymentRequestRepository.save(pending);
        }

        BigDecimal oldAmount = obligation.getAmountDue();
        if (oldAmount.compareTo(request.newAmountDue()) == 0) {
            throw new AppException("AMOUNT_UNCHANGED", "Số tiền mới phải khác số tiền hiện tại", HttpStatus.BAD_REQUEST);
        }

        obligation.setAmountDue(request.newAmountDue());
        feeObligationRepository.save(obligation);

        // Chỉ đổi số tiền phải đóng, đơn giá chốt của nghĩa vụ giữ nguyên.
        FeeObligationHistory history = new FeeObligationHistory();
        history.setObligationId(obligationId);
        history.setOldAmountDue(oldAmount);
        history.setNewAmountDue(request.newAmountDue());
        history.setOldUnitPrice(obligation.getUnitPriceSnapshot());
        history.setNewUnitPrice(obligation.getUnitPriceSnapshot());
        history.setReason(request.reason().trim());
        history.setChangedByAccountId(changedByAccountId);
        history.setResolutionStatus(FeeObligationHistory.ResolutionStatus.NOT_REQUIRED);
        feeObligationHistoryRepository.save(history);

        return mapObligations(List.of(obligation)).getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeObligationHistoryDto> getHistory(Long obligationId) {
        findObligationOrThrow(obligationId);
        List<FeeObligationHistory> rows = feeObligationHistoryRepository.findByObligationIdOrderByChangedAtDesc(obligationId);
        Map<Long, String> usernames = accountRepository.findAllById(
                        rows.stream().map(FeeObligationHistory::getChangedByAccountId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Account::getAccountId, Account::getUsername));
        return rows.stream().map(h -> new FeeObligationHistoryDto(
                String.valueOf(h.getId()),
                String.valueOf(h.getObligationId()),
                h.getOldAmountDue(),
                h.getNewAmountDue(),
                h.getOldUnitPrice(),
                h.getNewUnitPrice(),
                h.getReason(),
                String.valueOf(h.getChangedByAccountId()),
                usernames.get(h.getChangedByAccountId()),
                h.getChangedAt(),
                h.getResolutionStatus().name()
        )).toList();
    }

    private FeeObligation.PaymentStatus parseStatusFilter(String paymentStatus) {
        if (paymentStatus == null || paymentStatus.isBlank()) {
            return null;
        }
        try {
            return FeeObligation.PaymentStatus.valueOf(paymentStatus.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new AppException("INVALID_PAYMENT_STATUS",
                    "Trạng thái thanh toán không hợp lệ (chỉ hỗ trợ UNPAID, PAID, OVERDUE, CANCELLED)",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private List<FeeObligationDto> mapObligations(List<FeeObligation> obligations) {
        if (obligations.isEmpty()) {
            return List.of();
        }

        Map<Long, String> apartmentNumbers = apartmentQueryService.findAllActiveApartments().stream()
                .collect(Collectors.toMap(
                        s -> Long.valueOf(s.getApartmentId()),
                        BillableApartmentSnapshot::getApartmentNumber,
                        (a, b) -> a
                ));

        Set<Long> campaignIds = obligations.stream().map(FeeObligation::getCampaignId).collect(Collectors.toSet());
        Map<Long, CollectionCampaign> campaignMap = collectionCampaignRepository.findAllById(campaignIds).stream()
                .collect(Collectors.toMap(CollectionCampaign::getId, Function.identity()));

        Set<Long> feeTypeIds = campaignMap.values().stream().map(CollectionCampaign::getFeeTypeId).collect(Collectors.toSet());
        Map<Long, FeeType> feeTypeMap = feeTypeRepository.findAllById(feeTypeIds).stream()
                .collect(Collectors.toMap(FeeType::getId, Function.identity()));

        return obligations.stream().map(o -> {
            FeeObligationDto dto = new FeeObligationDto();
            dto.setId(o.getId());
            dto.setCampaignId(o.getCampaignId());
            dto.setApartmentId(o.getApartmentId());
            dto.setHouseholdId(o.getHouseholdId());
            dto.setApartmentNumber(apartmentNumbers.get(o.getApartmentId()));

            CollectionCampaign campaign = campaignMap.get(o.getCampaignId());
            if (campaign != null) {
                dto.setCampaignTitle(campaign.getTitle());
                dto.setFeePeriod(campaign.getCyclePeriod());
                dto.setDueDate(campaign.getDueDate());
                dto.setFeeTypeId(campaign.getFeeTypeId());
                FeeType feeType = feeTypeMap.get(campaign.getFeeTypeId());
                if (feeType != null) {
                    dto.setFeeTypeName(feeType.getName());
                }
            }

            dto.setAreaSnapshot(o.getAreaSnapshot());
            dto.setUnitPriceSnapshot(o.getUnitPriceSnapshot());
            dto.setAmountDue(o.getAmountDue());
            dto.setPaymentStatus(effectiveStatus(o, campaign).name());
            paymentRepository.findFirstByObligationIdAndPaymentStatus(o.getId(), Payment.PaymentStatus.CONFIRMED)
                    .ifPresent(payment -> dto.setPaidAt(payment.getPaidAt()));
            dto.setCreatedAt(o.getCreatedAt());
            return dto;
        }).toList();
    }

    private FeeObligation.PaymentStatus effectiveStatus(FeeObligation obligation, CollectionCampaign campaign) {
        if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.UNPAID
                && campaign != null
                && campaign.getDueDate() != null
                && LocalDate.now().isAfter(campaign.getDueDate())) {
            return FeeObligation.PaymentStatus.OVERDUE;
        }
        return obligation.getPaymentStatus();
    }

    private FeeObligation findObligationOrThrow(Long obligationId) {
        return feeObligationRepository.findById(obligationId)
                .orElseThrow(() -> new AppException("OBLIGATION_NOT_FOUND", "Không tìm thấy nghĩa vụ phí", HttpStatus.NOT_FOUND));
    }
}
