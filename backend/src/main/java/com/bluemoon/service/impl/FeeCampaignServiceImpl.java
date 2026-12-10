package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.*;
import com.bluemoon.dto.response.BillableApartmentSnapshot;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentApartmentScope;
import com.bluemoon.entity.CollectionCampaign;
import com.bluemoon.entity.FeeObligation;
import com.bluemoon.entity.FeeType;
import com.bluemoon.entity.Payment;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.CollectionCampaignRepository;
import com.bluemoon.repository.FeeObligationRepository;
import com.bluemoon.repository.FeeTypeRepository;
import com.bluemoon.repository.PaymentRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentQueryService;
import com.bluemoon.service.FeeCampaignService;
import com.bluemoon.service.FeeObligationQueryService;
import com.bluemoon.service.FeeTypeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Implementation cho Quản lý đợt thu phí bắt buộc (Module F05 - Long).
 * Giao tiếp sang F03 thông qua ApartmentQueryService, không truy cập trực tiếp ApartmentRepository.
 */
@Service
public class FeeCampaignServiceImpl implements FeeCampaignService {

    private static final Logger log = LoggerFactory.getLogger(FeeCampaignServiceImpl.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final BigDecimal MAX_UNIT_PRICE = new BigDecimal("999999999999.99");

    private final FeeTypeRepository feeTypeRepository;
    private final FeeTypeService feeTypeService;
    private final CollectionCampaignRepository collectionCampaignRepository;
    private final FeeObligationRepository feeObligationRepository;
    private final FeeObligationQueryService feeObligationQueryService;
    private final ApartmentQueryService apartmentQueryService;
    private final PaymentRepository paymentRepository;

    public FeeCampaignServiceImpl(FeeTypeRepository feeTypeRepository,
                                  FeeTypeService feeTypeService,
                                  CollectionCampaignRepository collectionCampaignRepository,
                                  FeeObligationRepository feeObligationRepository,
                                  FeeObligationQueryService feeObligationQueryService,
                                  ApartmentQueryService apartmentQueryService,
                                  PaymentRepository paymentRepository) {
        this.feeTypeRepository = feeTypeRepository;
        this.feeTypeService = feeTypeService;
        this.collectionCampaignRepository = collectionCampaignRepository;
        this.feeObligationRepository = feeObligationRepository;
        this.feeObligationQueryService = feeObligationQueryService;
        this.apartmentQueryService = apartmentQueryService;
        this.paymentRepository = paymentRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeTypeDto> getActiveFeeTypes() {
        return feeTypeService.getActiveFeeTypes();
    }

    @Override
    @Transactional(readOnly = true)
    public FeeCampaignPreviewResponse previewCampaign(FeeCampaignPreviewRequest request,
                                                      UserPrincipal viewer,
                                                      int page,
                                                      int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        FeeType feeType = findActiveFeeTypeOrThrow(request.getFeeTypeId());
        validateCampaignDates(request.getCollectionStartDate(), request.getDueDate());

        BigDecimal unitPrice = resolveAppliedUnitPrice(request.getCustomUnitPrice(), feeType, viewer);
        List<BillableApartmentSnapshot> targetApartments =
                resolveBillableApartments(request.getTarget(), request.getFeePeriod());

        List<FeeObligationPreviewItemDto> allItems = new ArrayList<>(targetApartments.size());
        BigDecimal totalAmount = BigDecimal.ZERO;

        for (BillableApartmentSnapshot apt : targetApartments) {
            BigDecimal areaSnapshot = validateAndNormalizeArea(apt);
            BigDecimal amountDue = areaSnapshot.multiply(unitPrice).setScale(0, RoundingMode.HALF_UP);
            totalAmount = totalAmount.add(amountDue);

            allItems.add(new FeeObligationPreviewItemDto(
                    Long.parseLong(apt.getApartmentId()),
                    apt.getApartmentNumber(),
                    areaSnapshot,
                    unitPrice,
                    amountDue
            ));
        }

        int totalCount = allItems.size();
        int totalPages = totalCount == 0 ? 0 : (int) Math.ceil((double) totalCount / safeSize);
        int fromIndex = Math.min(safePage * safeSize, totalCount);
        int toIndex = Math.min(fromIndex + safeSize, totalCount);
        List<FeeObligationPreviewItemDto> pagedItems = List.copyOf(allItems.subList(fromIndex, toIndex));

        return new FeeCampaignPreviewResponse(
                unitPrice,
                totalCount,
                totalAmount,
                pagedItems,
                safePage,
                safeSize,
                totalCount,
                totalPages
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeeCampaignResponse createCampaign(CreateFeeCampaignRequest request, UserPrincipal viewer) {
        FeeType feeType = findActiveFeeTypeOrThrow(request.getFeeTypeId());
        validateCampaignDates(request.getCollectionStartDate(), request.getDueDate());

        // Chặn trùng feeType + feePeriod (áp dụng cả với campaign đã CANCELLED theo uq_campaign_fee_type_period)
        if (collectionCampaignRepository.existsByFeeTypeIdAndCyclePeriod(feeType.getId(), request.getFeePeriod())) {
            throw new AppException("DUPLICATE_FEE_CAMPAIGN",
                    "Đợt thu cho loại phí và kỳ này đã tồn tại", HttpStatus.CONFLICT);
        }

        BigDecimal unitPrice = resolveAppliedUnitPrice(request.getCustomUnitPrice(), feeType, viewer);
        List<BillableApartmentSnapshot> targetApartments =
                resolveBillableApartments(request.getTarget(), request.getFeePeriod());
        if (targetApartments.isEmpty()) {
            throw new AppException("NO_ACTIVE_APARTMENTS",
                    "Không có căn hộ nào có hộ gia đình đang ở trong kỳ này để tạo khoản thu",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }

        Long creatorId = (viewer != null && viewer.getAccountId() != null) ? viewer.getAccountId() : 1L;

        CollectionCampaign campaign = new CollectionCampaign();
        campaign.setFeeTypeId(feeType.getId());
        campaign.setTitle(request.getCampaignName().trim());
        campaign.setCyclePeriod(request.getFeePeriod());
        campaign.setAppliedUnitPrice(unitPrice);
        campaign.setStartDate(request.getCollectionStartDate());
        campaign.setDueDate(request.getDueDate());
        campaign.setStatus(CollectionCampaign.CampaignStatus.ACTIVE);
        campaign.setNotes(request.getDescription());
        campaign.setCreatedByAccountId(creatorId);

        CollectionCampaign savedCampaign;
        try {
            savedCampaign = collectionCampaignRepository.saveAndFlush(campaign);
        } catch (DataIntegrityViolationException ex) {
            throw new AppException("DUPLICATE_FEE_CAMPAIGN",
                    "Đợt thu cho loại phí và kỳ này đã tồn tại", HttpStatus.CONFLICT);
        }

        BigDecimal totalAmount = BigDecimal.ZERO;
        List<FeeObligation> obligations = new ArrayList<>(targetApartments.size());

        for (BillableApartmentSnapshot apt : targetApartments) {
            BigDecimal areaSnapshot = validateAndNormalizeArea(apt);
            BigDecimal amountDue = areaSnapshot.multiply(unitPrice).setScale(0, RoundingMode.HALF_UP);
            totalAmount = totalAmount.add(amountDue);

            FeeObligation obligation = new FeeObligation();
            obligation.setCampaignId(savedCampaign.getId());
            long apartmentId = Long.parseLong(apt.getApartmentId());
            obligation.setApartmentId(apartmentId);
            // Công nợ thuộc hộ gia đình đang ở căn hộ trong kỳ phí (schema revised_5, quy tắc 9).
            obligation.setHouseholdId(apartmentQueryService.findHouseholdIdForPeriod(apartmentId, request.getFeePeriod())
                    .orElseThrow(() -> new AppException("HOUSEHOLD_NOT_FOUND_FOR_PERIOD",
                            "Căn hộ " + apt.getApartmentNumber() + " không có hộ gia đình ở trong kỳ này",
                            HttpStatus.UNPROCESSABLE_ENTITY)));
            obligation.setAreaSnapshot(areaSnapshot);
            obligation.setUnitPriceSnapshot(unitPrice);
            obligation.setAmountDue(amountDue);
            obligation.setPaymentStatus(FeeObligation.PaymentStatus.UNPAID);

            obligations.add(obligation);
        }

        feeObligationRepository.saveAllAndFlush(obligations);

        log.info("Đã tạo đợt thu phí campaignId={} ('{}', kỳ {}) với {} nghĩa vụ phí, tổng phải thu {} VND",
                savedCampaign.getId(), savedCampaign.getTitle(), savedCampaign.getCyclePeriod(),
                obligations.size(), totalAmount);

        return buildCampaignResponse(savedCampaign, feeType, obligations);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeCampaignResponse> getCampaigns() {
        return getCampaignsListInternal(null, null, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FeeCampaignResponse> getCampaignsForViewer(UserPrincipal viewer,
                                                                   Long feeTypeId,
                                                                   String feePeriod,
                                                                   String status,
                                                                   int page,
                                                                   int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        CollectionCampaign.CampaignStatus statusEnum = parseCampaignStatusFilter(status);
        List<FeeCampaignResponse> filtered = getCampaignsListInternal(viewer, feeTypeId, feePeriod, statusEnum);

        int totalCount = filtered.size();
        int totalPages = totalCount == 0 ? 0 : (int) Math.ceil((double) totalCount / safeSize);
        int fromIndex = Math.min(safePage * safeSize, totalCount);
        int toIndex = Math.min(fromIndex + safeSize, totalCount);
        List<FeeCampaignResponse> slice = List.copyOf(filtered.subList(fromIndex, toIndex));

        return new PageResponse<>(slice, safePage, safeSize, totalCount, totalPages);
    }

    @Override
    @Transactional(readOnly = true)
    public FeeCampaignResponse getCampaignById(UserPrincipal viewer, Long campaignId) {
        CollectionCampaign campaign = findCampaignOrThrow(campaignId);

        if (viewer != null && "RESIDENT".equalsIgnoreCase(viewer.getRole())) {
            ResidentApartmentScope scope = apartmentQueryService.getCurrentApartmentForAccount(viewer.getAccountId());
            Long residentHouseholdId = scope.getHouseholdId();
            if (residentHouseholdId == null
                    || feeObligationRepository.findByCampaignIdAndHouseholdId(campaignId, residentHouseholdId).isEmpty()) {
                throw new AppException("RESIDENT_APARTMENT_SCOPE_FORBIDDEN",
                        "Cư dân chỉ được xem đợt thu áp dụng cho hộ gia đình hiện tại của mình", HttpStatus.FORBIDDEN);
            }
        }

        FeeType feeType = feeTypeRepository.findById(campaign.getFeeTypeId()).orElse(null);
        List<FeeObligation> obligations = feeObligationRepository.findByCampaignId(campaign.getId());
        return buildCampaignResponse(campaign, feeType, obligations);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeeCampaignResponse updateCampaign(Long campaignId, UpdateFeeCampaignRequest request) {
        if (request == null) {
            throw new AppException("VALIDATION_FAILED", "Dữ liệu cập nhật không được để trống", HttpStatus.BAD_REQUEST);
        }
        if (request.hasImmutableFieldAttempt()) {
            throw new AppException("IMMUTABLE_FIELD_UPDATE_FORBIDDEN",
                    "Không được phép sửa loại phí, kỳ thu, đơn giá, đối tượng áp dụng hoặc số tiền đã chốt",
                    HttpStatus.BAD_REQUEST);
        }

        CollectionCampaign campaign = findCampaignOrThrow(campaignId);
        if (campaign.getStatus() == CollectionCampaign.CampaignStatus.CANCELLED
                || campaign.getStatus() == CollectionCampaign.CampaignStatus.CLOSED) {
            throw new AppException("INVALID_CAMPAIGN_STATE",
                    "Không thể chỉnh sửa đợt thu đã đóng hoặc đã hủy", HttpStatus.CONFLICT);
        }

        if (request.getCampaignName() != null) {
            String trimmedName = request.getCampaignName().trim();
            if (trimmedName.isEmpty()) {
                throw new AppException("VALIDATION_FAILED", "campaignName không được để trống", HttpStatus.BAD_REQUEST);
            }
            campaign.setTitle(trimmedName);
        }

        if (request.getDueDate() != null) {
            validateCampaignDates(campaign.getStartDate(), request.getDueDate());
            campaign.setDueDate(request.getDueDate());
        }

        if (request.getDescription() != null) {
            campaign.setNotes(request.getDescription());
        }

        CollectionCampaign saved = collectionCampaignRepository.save(campaign);
        FeeType feeType = feeTypeRepository.findById(saved.getFeeTypeId()).orElse(null);
        List<FeeObligation> obligations = feeObligationRepository.findByCampaignId(saved.getId());
        return buildCampaignResponse(saved, feeType, obligations);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeeCampaignResponse cancelCampaign(Long campaignId, Long currentAccountId) {
        CollectionCampaign campaign = findCampaignOrThrow(campaignId);
        if (campaign.getStatus() == CollectionCampaign.CampaignStatus.CANCELLED) {
            throw new AppException("CAMPAIGN_ALREADY_CANCELLED",
                    "Đợt thu phí này đã ở trạng thái hủy", HttpStatus.CONFLICT);
        }

        List<FeeObligation> obligations = feeObligationRepository.findByCampaignId(campaignId);
        for (FeeObligation obligation : obligations) {
            if (obligation.getPaymentStatus() == FeeObligation.PaymentStatus.PAID
                    || paymentRepository.findFirstByObligationIdAndPaymentStatus(
                            obligation.getId(), Payment.PaymentStatus.CONFIRMED).isPresent()) {
                throw new AppException("CAMPAIGN_HAS_CONFIRMED_PAYMENT",
                        "Không thể hủy đợt thu đã có giao dịch thanh toán CONFIRMED còn hiệu lực; phải đảo thanh toán trước",
                        HttpStatus.CONFLICT);
            }
        }

        campaign.setStatus(CollectionCampaign.CampaignStatus.CANCELLED);
        CollectionCampaign savedCampaign = collectionCampaignRepository.save(campaign);

        for (FeeObligation obligation : obligations) {
            obligation.setPaymentStatus(FeeObligation.PaymentStatus.CANCELLED);
        }
        if (!obligations.isEmpty()) {
            feeObligationRepository.saveAll(obligations);
        }

        log.info("BQT (accountId={}) đã hủy đợt thu campaignId={} và {} nghĩa vụ phí liên quan",
                currentAccountId, campaignId, obligations.size());

        FeeType feeType = feeTypeRepository.findById(savedCampaign.getFeeTypeId()).orElse(null);
        return buildCampaignResponse(savedCampaign, feeType, obligations);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeObligationDto> getObligations(Long campaignId, Long apartmentId) {
        return feeObligationQueryService.getObligationsForViewer(null, campaignId, apartmentId);
    }

    private List<FeeCampaignResponse> getCampaignsListInternal(UserPrincipal viewer,
                                                               Long feeTypeId,
                                                               String feePeriod,
                                                               CollectionCampaign.CampaignStatus statusEnum) {
        List<CollectionCampaign> campaigns;
        if (viewer != null && "RESIDENT".equalsIgnoreCase(viewer.getRole())) {
            ResidentApartmentScope scope = apartmentQueryService.getCurrentApartmentForAccount(viewer.getAccountId());
            Long residentHouseholdId = scope.getHouseholdId();
            if (residentHouseholdId == null) {
                return List.of();
            }
            Set<Long> residentCampaignIds = feeObligationRepository.findByHouseholdId(residentHouseholdId).stream()
                    .map(FeeObligation::getCampaignId)
                    .collect(Collectors.toSet());
            if (residentCampaignIds.isEmpty()) {
                return List.of();
            }
            campaigns = collectionCampaignRepository.findByIdInOrderByCyclePeriodDescIdDesc(residentCampaignIds);
        } else {
            campaigns = collectionCampaignRepository.findAllByOrderByCyclePeriodDescIdDesc();
        }

        if (campaigns.isEmpty()) {
            return List.of();
        }

        List<CollectionCampaign> matched = campaigns.stream()
                .filter(c -> feeTypeId == null || feeTypeId.equals(c.getFeeTypeId()))
                .filter(c -> feePeriod == null || feePeriod.isBlank() || feePeriod.trim().equals(c.getCyclePeriod()))
                .filter(c -> statusEnum == null || statusEnum == c.getStatus())
                .toList();

        if (matched.isEmpty()) {
            return List.of();
        }

        Set<Long> feeTypeIds = matched.stream().map(CollectionCampaign::getFeeTypeId).collect(Collectors.toSet());
        Map<Long, FeeType> feeTypeMap = feeTypeRepository.findAllById(feeTypeIds).stream()
                .collect(Collectors.toMap(FeeType::getId, Function.identity()));

        Set<Long> campaignIds = matched.stream().map(CollectionCampaign::getId).collect(Collectors.toSet());
        Map<Long, List<FeeObligation>> obligationsByCampaign = feeObligationRepository.findByCampaignIdIn(campaignIds).stream()
                .collect(Collectors.groupingBy(FeeObligation::getCampaignId));

        return matched.stream()
                .map(camp -> buildCampaignResponse(
                        camp,
                        feeTypeMap.get(camp.getFeeTypeId()),
                        obligationsByCampaign.getOrDefault(camp.getId(), List.of())
                ))
                .toList();
    }

    private FeeCampaignResponse buildCampaignResponse(CollectionCampaign camp,
                                                      FeeType feeType,
                                                      List<FeeObligation> obligations) {
        FeeCampaignResponse res = new FeeCampaignResponse();
        res.setId(camp.getId());
        res.setFeeTypeId(camp.getFeeTypeId());
        if (feeType != null) {
            res.setFeeTypeName(feeType.getName());
        }
        res.setTitle(camp.getTitle());
        res.setCyclePeriod(camp.getCyclePeriod());
        res.setAppliedUnitPrice(camp.getAppliedUnitPrice());
        res.setStartDate(camp.getStartDate());
        res.setDueDate(camp.getDueDate());
        res.setDescription(camp.getNotes());
        res.setStatus(camp.getStatus() != null ? camp.getStatus().name() : null);
        res.setCreatedByAccountId(camp.getCreatedByAccountId());
        res.setCreatedAt(camp.getCreatedAt());

        res.setTotalApartments(obligations.size());
        res.setTotalAmount(obligations.stream()
                .map(FeeObligation::getAmountDue)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        return res;
    }

    private CollectionCampaign findCampaignOrThrow(Long campaignId) {
        return collectionCampaignRepository.findById(campaignId)
                .orElseThrow(() -> new AppException("CAMPAIGN_NOT_FOUND", "Không tìm thấy đợt thu phí", HttpStatus.NOT_FOUND));
    }

    private CollectionCampaign.CampaignStatus parseCampaignStatusFilter(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return CollectionCampaign.CampaignStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new AppException("INVALID_CAMPAIGN_STATUS",
                    "Trạng thái đợt thu không hợp lệ (chỉ hỗ trợ DRAFT, ACTIVE, CLOSED, CANCELLED)",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private void validateCampaignDates(LocalDate startDate, LocalDate dueDate) {
        if (startDate == null || dueDate == null || dueDate.isBefore(startDate)) {
            throw new AppException("INVALID_DUE_DATE", "Hạn nộp không được trước ngày bắt đầu thu", HttpStatus.BAD_REQUEST);
        }
    }

    private BigDecimal validateAndNormalizeArea(BillableApartmentSnapshot apt) {
        BigDecimal area = apt.getArea();
        if (area == null || area.compareTo(BigDecimal.ZERO) <= 0) {
            throw new AppException("INVALID_APARTMENT_AREA",
                    "Diện tích căn hộ " + apt.getApartmentNumber() + " không hợp lệ",
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return area.setScale(2, RoundingMode.HALF_UP);
    }

    private FeeType findActiveFeeTypeOrThrow(Long feeTypeId) {
        FeeType feeType = feeTypeRepository.findById(feeTypeId)
                .orElseThrow(() -> new AppException("FEE_TYPE_NOT_FOUND", "Không tìm thấy loại khoản thu", HttpStatus.NOT_FOUND));
        if (!Boolean.TRUE.equals(feeType.getIsActive())) {
            throw new AppException("FEE_TYPE_INACTIVE", "Loại khoản thu đang ngừng hoạt động", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return feeType;
    }

    private BigDecimal resolveAppliedUnitPrice(BigDecimal customUnitPrice, FeeType feeType, UserPrincipal viewer) {
        BigDecimal defaultPrice = feeType.getDefaultUnitPrice() != null
                ? feeType.getDefaultUnitPrice().setScale(2, RoundingMode.HALF_UP)
                : null;
        if (defaultPrice == null || defaultPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new AppException("INVALID_UNIT_PRICE", "Loại phí chưa có đơn giá mặc định hợp lệ", HttpStatus.UNPROCESSABLE_ENTITY);
        }

        if (customUnitPrice == null) {
            return defaultPrice;
        }
        if (customUnitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new AppException("INVALID_UNIT_PRICE", "Đơn giá thu phí không được nhỏ hơn 0", HttpStatus.BAD_REQUEST);
        }

        BigDecimal normalizedCustom = customUnitPrice.setScale(2, RoundingMode.HALF_UP);
        if (normalizedCustom.compareTo(MAX_UNIT_PRICE) > 0) {
            throw new AppException("INVALID_UNIT_PRICE", "Đơn giá vượt quá giới hạn tối đa cho phép", HttpStatus.BAD_REQUEST);
        }

        if (normalizedCustom.compareTo(defaultPrice) != 0
                && viewer != null
                && !"BQT".equalsIgnoreCase(viewer.getRole())) {
            throw new AppException("FORBIDDEN", "Chỉ Ban quản trị (BQT) mới có quyền thay đổi đơn giá tính phí", HttpStatus.FORBIDDEN);
        }

        return normalizedCustom;
    }

    /** Chỉ căn hộ có hộ gia đình ở trong kỳ phí mới phát sinh khoản thu (nghĩa vụ thuộc hộ gia đình). */
    private List<BillableApartmentSnapshot> resolveBillableApartments(CampaignTargetDto target, String feePeriod) {
        return resolveTargetApartments(target).stream()
                .filter(apt -> apartmentQueryService
                        .findHouseholdIdForPeriod(Long.parseLong(apt.getApartmentId()), feePeriod).isPresent())
                .toList();
    }

    private List<BillableApartmentSnapshot> resolveTargetApartments(CampaignTargetDto target) {
        if (target == null || target.getMode() == null || target.getMode().isBlank()) {
            return apartmentQueryService.findAllActiveApartments();
        }
        String mode = target.getMode().trim();
        if ("ALL_ACTIVE".equalsIgnoreCase(mode)) {
            return apartmentQueryService.findAllActiveApartments();
        }
        if ("ONE_APARTMENT".equalsIgnoreCase(mode)) {
            if (target.getApartmentId() == null || target.getApartmentId().isBlank()) {
                throw new AppException("VALIDATION_FAILED", "Phải chỉ định apartmentId khi chọn chế độ ONE_APARTMENT", HttpStatus.BAD_REQUEST);
            }
            BillableApartmentSnapshot single = apartmentQueryService.getActiveApartment(target.getApartmentId().trim());
            return List.of(single);
        }
        throw new AppException("INVALID_TARGET_MODE", "Chế độ target chỉ hỗ trợ ALL_ACTIVE hoặc ONE_APARTMENT", HttpStatus.BAD_REQUEST);
    }
}
