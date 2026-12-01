package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.*;
import com.bluemoon.dto.response.BillableApartmentSnapshot;
import com.bluemoon.entity.CollectionCampaign;
import com.bluemoon.entity.FeeObligation;
import com.bluemoon.entity.FeeType;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.CollectionCampaignRepository;
import com.bluemoon.repository.FeeObligationRepository;
import com.bluemoon.repository.FeeTypeRepository;
import com.bluemoon.service.ApartmentQueryService;
import com.bluemoon.service.FeeCampaignService;
import com.bluemoon.service.FeeObligationQueryService;
import com.bluemoon.service.FeeTypeService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

    private final FeeTypeRepository feeTypeRepository;
    private final FeeTypeService feeTypeService;
    private final CollectionCampaignRepository collectionCampaignRepository;
    private final FeeObligationRepository feeObligationRepository;
    private final FeeObligationQueryService feeObligationQueryService;
    private final ApartmentQueryService apartmentQueryService;

    public FeeCampaignServiceImpl(FeeTypeRepository feeTypeRepository,
                                  FeeTypeService feeTypeService,
                                  CollectionCampaignRepository collectionCampaignRepository,
                                  FeeObligationRepository feeObligationRepository,
                                  FeeObligationQueryService feeObligationQueryService,
                                  ApartmentQueryService apartmentQueryService) {
        this.feeTypeRepository = feeTypeRepository;
        this.feeTypeService = feeTypeService;
        this.collectionCampaignRepository = collectionCampaignRepository;
        this.feeObligationRepository = feeObligationRepository;
        this.feeObligationQueryService = feeObligationQueryService;
        this.apartmentQueryService = apartmentQueryService;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeTypeDto> getActiveFeeTypes() {
        return feeTypeService.getActiveFeeTypes();
    }

    @Override
    @Transactional(readOnly = true)
    public FeeCampaignPreviewResponse previewCampaign(FeeCampaignPreviewRequest request) {
        FeeType feeType = findActiveFeeTypeOrThrow(request.getFeeTypeId());
        if (request.getDueDate().isBefore(request.getCollectionStartDate())) {
            throw new AppException("INVALID_DUE_DATE", "Hạn nộp không được trước ngày bắt đầu thu", HttpStatus.BAD_REQUEST);
        }

        BigDecimal unitPrice = resolveAppliedUnitPrice(request.getCustomUnitPrice(), feeType);
        List<BillableApartmentSnapshot> targetApartments = resolveTargetApartments(request.getTarget());
        List<FeeObligationPreviewItemDto> items = new ArrayList<>(targetApartments.size());
        BigDecimal totalAmount = BigDecimal.ZERO;

        for (BillableApartmentSnapshot apt : targetApartments) {
            BigDecimal area = apt.getArea() != null ? apt.getArea() : BigDecimal.ZERO;
            BigDecimal amountDue = area.multiply(unitPrice).setScale(0, RoundingMode.HALF_UP);
            totalAmount = totalAmount.add(amountDue);

            items.add(new FeeObligationPreviewItemDto(
                    Long.parseLong(apt.getApartmentId()),
                    apt.getApartmentNumber(),
                    area,
                    unitPrice,
                    amountDue
            ));
        }

        return new FeeCampaignPreviewResponse(unitPrice, items.size(), totalAmount, items);
    }

    @Override
    @Transactional
    public FeeCampaignResponse createCampaign(CreateFeeCampaignRequest request, Long currentAccountId) {
        FeeType feeType = findActiveFeeTypeOrThrow(request.getFeeTypeId());
        if (request.getDueDate().isBefore(request.getCollectionStartDate())) {
            throw new AppException("INVALID_DUE_DATE", "Hạn nộp không được trước ngày bắt đầu thu", HttpStatus.BAD_REQUEST);
        }

        if (collectionCampaignRepository.existsByFeeTypeIdAndCyclePeriod(feeType.getId(), request.getFeePeriod())) {
            throw new AppException("DUPLICATE_FEE_CAMPAIGN", "Đợt thu cho loại phí và kỳ này đã tồn tại", HttpStatus.CONFLICT);
        }

        BigDecimal unitPrice = resolveAppliedUnitPrice(request.getCustomUnitPrice(), feeType);
        List<BillableApartmentSnapshot> targetApartments = resolveTargetApartments(request.getTarget());

        CollectionCampaign campaign = new CollectionCampaign();
        campaign.setFeeTypeId(feeType.getId());
        campaign.setTitle(request.getCampaignName().trim());
        campaign.setCyclePeriod(request.getFeePeriod());
        campaign.setAppliedUnitPrice(unitPrice);
        campaign.setStartDate(request.getCollectionStartDate());
        campaign.setDueDate(request.getDueDate());
        campaign.setStatus(CollectionCampaign.CampaignStatus.ACTIVE);
        campaign.setNotes(request.getDescription());
        campaign.setCreatedByAccountId(currentAccountId != null ? currentAccountId : 1L);

        CollectionCampaign savedCampaign = collectionCampaignRepository.save(campaign);

        BigDecimal totalAmount = BigDecimal.ZERO;
        List<FeeObligation> obligations = new ArrayList<>(targetApartments.size());

        for (BillableApartmentSnapshot apt : targetApartments) {
            BigDecimal area = apt.getArea() != null ? apt.getArea() : BigDecimal.ZERO;
            BigDecimal amountDue = area.multiply(unitPrice).setScale(0, RoundingMode.HALF_UP);
            totalAmount = totalAmount.add(amountDue);

            FeeObligation obligation = new FeeObligation();
            obligation.setCampaignId(savedCampaign.getId());
            obligation.setApartmentId(Long.parseLong(apt.getApartmentId()));
            obligation.setAreaSnapshot(area);
            obligation.setUnitPriceSnapshot(unitPrice);
            obligation.setAmountDue(amountDue);
            obligation.setPaymentStatus(FeeObligation.PaymentStatus.UNPAID);

            obligations.add(obligation);
        }

        feeObligationRepository.saveAll(obligations);

        FeeCampaignResponse response = new FeeCampaignResponse();
        response.setId(savedCampaign.getId());
        response.setFeeTypeId(savedCampaign.getFeeTypeId());
        response.setFeeTypeName(feeType.getName());
        response.setTitle(savedCampaign.getTitle());
        response.setCyclePeriod(savedCampaign.getCyclePeriod());
        response.setAppliedUnitPrice(savedCampaign.getAppliedUnitPrice());
        response.setStartDate(savedCampaign.getStartDate());
        response.setDueDate(savedCampaign.getDueDate());
        response.setStatus(savedCampaign.getStatus().name());
        response.setTotalApartments(obligations.size());
        response.setTotalAmount(totalAmount);
        response.setCreatedAt(savedCampaign.getCreatedAt());

        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeCampaignResponse> getCampaigns() {
        List<CollectionCampaign> campaigns = collectionCampaignRepository.findAllByOrderByCyclePeriodDescIdDesc();
        if (campaigns.isEmpty()) {
            return List.of();
        }

        Set<Long> feeTypeIds = campaigns.stream().map(CollectionCampaign::getFeeTypeId).collect(Collectors.toSet());
        Map<Long, FeeType> feeTypeMap = feeTypeRepository.findAllById(feeTypeIds).stream()
                .collect(Collectors.toMap(FeeType::getId, Function.identity()));

        Set<Long> campaignIds = campaigns.stream().map(CollectionCampaign::getId).collect(Collectors.toSet());
        Map<Long, List<FeeObligation>> obligationsByCampaign = feeObligationRepository.findByCampaignIdIn(campaignIds).stream()
                .collect(Collectors.groupingBy(FeeObligation::getCampaignId));

        return campaigns.stream()
                .map(camp -> {
                    FeeCampaignResponse res = new FeeCampaignResponse();
                    res.setId(camp.getId());
                    res.setFeeTypeId(camp.getFeeTypeId());
                    FeeType feeType = feeTypeMap.get(camp.getFeeTypeId());
                    if (feeType != null) {
                        res.setFeeTypeName(feeType.getName());
                    }
                    res.setTitle(camp.getTitle());
                    res.setCyclePeriod(camp.getCyclePeriod());
                    res.setAppliedUnitPrice(camp.getAppliedUnitPrice());
                    res.setStartDate(camp.getStartDate());
                    res.setDueDate(camp.getDueDate());
                    res.setStatus(camp.getStatus().name());
                    res.setCreatedAt(camp.getCreatedAt());

                    List<FeeObligation> obligations = obligationsByCampaign.getOrDefault(camp.getId(), List.of());
                    res.setTotalApartments(obligations.size());
                    res.setTotalAmount(obligations.stream()
                            .map(FeeObligation::getAmountDue)
                            .reduce(BigDecimal.ZERO, BigDecimal::add));
                    return res;
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeeObligationDto> getObligations(Long campaignId, Long apartmentId) {
        return feeObligationQueryService.getObligationsForViewer(null, campaignId, apartmentId);
    }

    private FeeType findActiveFeeTypeOrThrow(Long feeTypeId) {
        FeeType feeType = feeTypeRepository.findById(feeTypeId)
                .orElseThrow(() -> new AppException("FEE_TYPE_NOT_FOUND", "Không tìm thấy loại khoản thu", HttpStatus.NOT_FOUND));
        if (!Boolean.TRUE.equals(feeType.getIsActive())) {
            throw new AppException("FEE_TYPE_INACTIVE", "Loại khoản thu đang ngừng hoạt động", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return feeType;
    }

    private BigDecimal resolveAppliedUnitPrice(BigDecimal customUnitPrice, FeeType feeType) {
        BigDecimal unitPrice = customUnitPrice != null ? customUnitPrice : feeType.getDefaultUnitPrice();
        if (unitPrice == null || unitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new AppException("INVALID_UNIT_PRICE", "Đơn giá thu phí không hợp lệ", HttpStatus.BAD_REQUEST);
        }
        return unitPrice.setScale(2, RoundingMode.HALF_UP);
    }

    private List<BillableApartmentSnapshot> resolveTargetApartments(CampaignTargetDto target) {
        if (target == null || target.getMode() == null || "ALL_ACTIVE".equalsIgnoreCase(target.getMode())) {
            return apartmentQueryService.findAllActiveApartments();
        }
        if ("ONE_APARTMENT".equalsIgnoreCase(target.getMode())) {
            if (target.getApartmentId() == null) {
                throw new AppException("VALIDATION_FAILED", "Phải chỉ định apartmentId khi chọn chế độ ONE_APARTMENT", HttpStatus.BAD_REQUEST);
            }
            BillableApartmentSnapshot single = apartmentQueryService.getActiveApartment(String.valueOf(target.getApartmentId()));
            return List.of(single);
        }
        throw new AppException("INVALID_TARGET_MODE", "Chế độ target chỉ hỗ trợ ALL_ACTIVE hoặc ONE_APARTMENT", HttpStatus.BAD_REQUEST);
    }
}
