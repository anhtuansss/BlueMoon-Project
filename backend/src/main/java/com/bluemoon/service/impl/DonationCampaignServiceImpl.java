package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.CreateDonationCampaignRequest;
import com.bluemoon.dto.fee.DonationCampaignResponse;
import com.bluemoon.dto.fee.UpdateDonationCampaignRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.DonationCampaign;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.DonationCampaignRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.DonationCampaignQueryService;
import com.bluemoon.service.DonationCampaignService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Implementation cho Chiến dịch đóng góp tự nguyện (Module F05 - Long - W1-13).
 * Nghiệp vụ cốt lõi:
 * - Đóng góp tự nguyện bắt đầu ở trạng thái DRAFT, gọi /activate để chuyển sang ACTIVE nhận đóng góp.
 * - Tuyệt đối KHÔNG tạo ra bản ghi FeeObligation (không sinh công nợ, không có donation outstanding).
 */
@Service
public class DonationCampaignServiceImpl implements DonationCampaignService, DonationCampaignQueryService {

    private static final Logger log = LoggerFactory.getLogger(DonationCampaignServiceImpl.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final BigDecimal MAX_TARGET_AMOUNT = new BigDecimal("9999999999999999");

    private final DonationCampaignRepository donationCampaignRepository;

    public DonationCampaignServiceImpl(DonationCampaignRepository donationCampaignRepository) {
        this.donationCampaignRepository = donationCampaignRepository;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DonationCampaignResponse createCampaign(CreateDonationCampaignRequest request, Long currentAccountId) {
        validateDates(request.getStartDate(), request.getEndDate());
        BigDecimal normalizedTarget = normalizeTargetAmount(request.getTargetAmount());

        DonationCampaign campaign = new DonationCampaign();
        campaign.setTitle(request.getCampaignName().trim());
        campaign.setNotes(request.getDescription());
        campaign.setStartDate(request.getStartDate());
        campaign.setEndDate(request.getEndDate());
        campaign.setTargetAmount(normalizedTarget);
        campaign.setStatus(DonationCampaign.DonationStatus.DRAFT);
        campaign.setCreatedByAccountId(currentAccountId != null ? currentAccountId : 1L);

        DonationCampaign saved = donationCampaignRepository.save(campaign);
        log.info("Đã tạo chiến dịch đóng góp tự nguyện id={} ('{}', trạng thái={}) — không phát sinh công nợ",
                saved.getId(), saved.getTitle(), saved.getStatus());
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DonationCampaignResponse> getCampaigns(UserPrincipal viewer) {
        if (viewer != null && "RESIDENT".equalsIgnoreCase(viewer.getRole())) {
            return donationCampaignRepository.findByStatusInOrderByCreatedAtDescIdDesc(
                            List.of(DonationCampaign.DonationStatus.ACTIVE, DonationCampaign.DonationStatus.CLOSED))
                    .stream()
                    .map(this::toResponse)
                    .toList();
        }
        return donationCampaignRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DonationCampaignResponse> getCampaignsPage(UserPrincipal viewer,
                                                                   String status,
                                                                   int page,
                                                                   int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        DonationCampaign.DonationStatus filterStatus = parseStatusFilter(status);
        List<DonationCampaignResponse> base = getCampaigns(viewer);
        if (filterStatus != null) {
            String target = filterStatus.name();
            base = base.stream()
                    .filter(c -> target.equalsIgnoreCase(c.getStatus()))
                    .toList();
        }

        int totalCount = base.size();
        int totalPages = totalCount == 0 ? 0 : (int) Math.ceil((double) totalCount / safeSize);
        int fromIndex = Math.min(safePage * safeSize, totalCount);
        int toIndex = Math.min(fromIndex + safeSize, totalCount);
        List<DonationCampaignResponse> slice = List.copyOf(base.subList(fromIndex, toIndex));

        return new PageResponse<>(slice, safePage, safeSize, totalCount, totalPages);
    }

    @Override
    @Transactional(readOnly = true)
    public DonationCampaignResponse getCampaignById(UserPrincipal viewer, Long donationCampaignId) {
        DonationCampaign campaign = findOrThrow(donationCampaignId);
        if (viewer != null && "RESIDENT".equalsIgnoreCase(viewer.getRole())) {
            if (campaign.getStatus() == DonationCampaign.DonationStatus.DRAFT
                    || campaign.getStatus() == DonationCampaign.DonationStatus.CANCELLED) {
                throw new AppException("FORBIDDEN",
                        "Cư dân chỉ được xem các đợt đóng góp đang mở hoặc đã kết thúc", HttpStatus.FORBIDDEN);
            }
        }
        return toResponse(campaign);
    }

    @Override
    @Transactional(readOnly = true)
    public DonationCampaignResponse getActiveDonationCampaign(Long donationCampaignId) {
        DonationCampaign campaign = findOrThrow(donationCampaignId);
        if (campaign.getStatus() != DonationCampaign.DonationStatus.ACTIVE) {
            throw new AppException("DONATION_CAMPAIGN_NOT_ACTIVE",
                    "Chiến dịch đóng góp không ở trạng thái đang tiếp nhận (ACTIVE)", HttpStatus.CONFLICT);
        }
        return toResponse(campaign);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DonationCampaignResponse updateCampaign(Long donationCampaignId, UpdateDonationCampaignRequest request) {
        if (request == null) {
            throw new AppException("VALIDATION_FAILED", "Dữ liệu cập nhật không được để trống", HttpStatus.BAD_REQUEST);
        }

        DonationCampaign campaign = findOrThrow(donationCampaignId);
        if (campaign.getStatus() == DonationCampaign.DonationStatus.CLOSED
                || campaign.getStatus() == DonationCampaign.DonationStatus.CANCELLED) {
            throw new AppException("INVALID_CAMPAIGN_STATE",
                    "Không thể chỉnh sửa đợt đóng góp đã đóng hoặc đã hủy", HttpStatus.CONFLICT);
        }

        LocalDate nextStart = request.getStartDate() != null ? request.getStartDate() : campaign.getStartDate();
        LocalDate nextEnd = request.getEndDate() != null ? request.getEndDate() : campaign.getEndDate();
        validateDates(nextStart, nextEnd);

        if (request.getCampaignName() != null) {
            String trimmed = request.getCampaignName().trim();
            if (trimmed.isEmpty()) {
                throw new AppException("VALIDATION_FAILED", "campaignName không được để trống", HttpStatus.BAD_REQUEST);
            }
            campaign.setTitle(trimmed);
        }
        if (request.getDescription() != null) {
            campaign.setNotes(request.getDescription());
        }
        campaign.setStartDate(nextStart);
        campaign.setEndDate(nextEnd);
        if (request.getTargetAmount() != null) {
            campaign.setTargetAmount(normalizeTargetAmount(request.getTargetAmount()));
        }

        return toResponse(donationCampaignRepository.save(campaign));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DonationCampaignResponse activateCampaign(Long donationCampaignId) {
        DonationCampaign campaign = findOrThrow(donationCampaignId);
        if (campaign.getStatus() == DonationCampaign.DonationStatus.ACTIVE) {
            return toResponse(campaign);
        }
        if (campaign.getStatus() != DonationCampaign.DonationStatus.DRAFT) {
            throw new AppException("INVALID_CAMPAIGN_STATE",
                    "Chỉ có thể kích hoạt đợt đóng góp đang ở trạng thái DRAFT", HttpStatus.CONFLICT);
        }
        campaign.setStatus(DonationCampaign.DonationStatus.ACTIVE);
        DonationCampaign saved = donationCampaignRepository.save(campaign);
        log.info("Đã kích hoạt (ACTIVE) chiến dịch đóng góp tự nguyện id={}", saved.getId());
        return toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DonationCampaignResponse closeCampaign(Long donationCampaignId) {
        DonationCampaign campaign = findOrThrow(donationCampaignId);
        if (campaign.getStatus() == DonationCampaign.DonationStatus.CLOSED) {
            return toResponse(campaign);
        }
        if (campaign.getStatus() != DonationCampaign.DonationStatus.ACTIVE) {
            throw new AppException("INVALID_CAMPAIGN_STATE",
                    "Chỉ có thể đóng đợt đóng góp đang ở trạng thái ACTIVE", HttpStatus.CONFLICT);
        }
        campaign.setStatus(DonationCampaign.DonationStatus.CLOSED);
        DonationCampaign saved = donationCampaignRepository.save(campaign);
        log.info("Đã đóng (CLOSED) chiến dịch đóng góp tự nguyện id={}", saved.getId());
        return toResponse(saved);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DonationCampaignResponse cancelCampaign(Long donationCampaignId) {
        DonationCampaign campaign = findOrThrow(donationCampaignId);
        if (campaign.getStatus() == DonationCampaign.DonationStatus.CANCELLED) {
            return toResponse(campaign);
        }
        if (campaign.getStatus() == DonationCampaign.DonationStatus.CLOSED) {
            throw new AppException("INVALID_CAMPAIGN_STATE",
                    "Không thể hủy đợt đóng góp đã kết thúc", HttpStatus.CONFLICT);
        }
        campaign.setStatus(DonationCampaign.DonationStatus.CANCELLED);
        DonationCampaign saved = donationCampaignRepository.save(campaign);
        log.info("Đã hủy (CANCELLED) chiến dịch đóng góp tự nguyện id={}", saved.getId());
        return toResponse(saved);
    }

    private BigDecimal normalizeTargetAmount(BigDecimal targetAmount) {
        if (targetAmount == null) {
            return null;
        }
        if (targetAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new AppException("INVALID_TARGET_AMOUNT",
                    "Mục tiêu đóng góp phải lớn hơn hoặc bằng 0", HttpStatus.BAD_REQUEST);
        }
        BigDecimal rounded = targetAmount.setScale(0, RoundingMode.HALF_UP);
        if (rounded.compareTo(MAX_TARGET_AMOUNT) > 0) {
            throw new AppException("INVALID_TARGET_AMOUNT",
                    "Mục tiêu đóng góp vượt quá giới hạn tối đa cho phép", HttpStatus.BAD_REQUEST);
        }
        return rounded;
    }

    private DonationCampaign.DonationStatus parseStatusFilter(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return DonationCampaign.DonationStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new AppException("INVALID_CAMPAIGN_STATUS",
                    "Trạng thái đợt đóng góp không hợp lệ (chỉ hỗ trợ DRAFT, ACTIVE, CLOSED, CANCELLED)",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private void validateDates(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            throw new AppException("INVALID_CAMPAIGN_DATES",
                    "Ngày kết thúc đóng góp không được trước ngày bắt đầu", HttpStatus.BAD_REQUEST);
        }
    }

    private DonationCampaign findOrThrow(Long id) {
        return donationCampaignRepository.findById(id)
                .orElseThrow(() -> new AppException("DONATION_CAMPAIGN_NOT_FOUND",
                        "Không tìm thấy đợt đóng góp tự nguyện", HttpStatus.NOT_FOUND));
    }

    private DonationCampaignResponse toResponse(DonationCampaign entity) {
        DonationCampaignResponse res = new DonationCampaignResponse();
        res.setId(entity.getId());
        res.setCampaignName(entity.getTitle());
        res.setDescription(entity.getNotes());
        res.setStartDate(entity.getStartDate());
        res.setEndDate(entity.getEndDate());
        res.setTargetAmount(entity.getTargetAmount());
        res.setStatus(entity.getStatus() != null ? entity.getStatus().name() : null);
        res.setCreatedByAccountId(entity.getCreatedByAccountId());
        res.setCreatedAt(entity.getCreatedAt());
        return res;
    }
}
