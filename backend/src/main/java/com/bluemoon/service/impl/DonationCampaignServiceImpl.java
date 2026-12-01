package com.bluemoon.service.impl;

import com.bluemoon.dto.fee.CreateDonationCampaignRequest;
import com.bluemoon.dto.fee.DonationCampaignResponse;
import com.bluemoon.dto.fee.UpdateDonationCampaignRequest;
import com.bluemoon.entity.DonationCampaign;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.DonationCampaignRepository;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.DonationCampaignService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Implementation cho Chiến dịch đóng góp tự nguyện (Module F05 - Long).
 * Nghiệp vụ cốt lõi: Đóng góp tự nguyện KHÔNG tạo ra bản ghi FeeObligation (không sinh công nợ).
 */
@Service
public class DonationCampaignServiceImpl implements DonationCampaignService {

    private final DonationCampaignRepository donationCampaignRepository;

    public DonationCampaignServiceImpl(DonationCampaignRepository donationCampaignRepository) {
        this.donationCampaignRepository = donationCampaignRepository;
    }

    @Override
    @Transactional
    public DonationCampaignResponse createCampaign(CreateDonationCampaignRequest request, Long currentAccountId) {
        validateDates(request.getStartDate(), request.getEndDate());

        DonationCampaign campaign = new DonationCampaign();
        campaign.setTitle(request.getCampaignName().trim());
        campaign.setNotes(request.getDescription());
        campaign.setStartDate(request.getStartDate());
        campaign.setEndDate(request.getEndDate());
        if (request.getTargetAmount() != null) {
            campaign.setTargetAmount(request.getTargetAmount().setScale(0, RoundingMode.HALF_UP));
        }
        campaign.setStatus(DonationCampaign.DonationStatus.DRAFT);
        campaign.setCreatedByAccountId(currentAccountId != null ? currentAccountId : 1L);

        return toResponse(donationCampaignRepository.save(campaign));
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
    public DonationCampaignResponse getCampaignById(UserPrincipal viewer, Long donationCampaignId) {
        DonationCampaign campaign = findOrThrow(donationCampaignId);
        if (viewer != null && "RESIDENT".equalsIgnoreCase(viewer.getRole())) {
            if (campaign.getStatus() == DonationCampaign.DonationStatus.DRAFT
                    || campaign.getStatus() == DonationCampaign.DonationStatus.CANCELLED) {
                throw new AppException("FORBIDDEN", "Cư dân không có quyền xem đợt đóng góp ở trạng thái này", HttpStatus.FORBIDDEN);
            }
        }
        return toResponse(campaign);
    }

    @Override
    @Transactional
    public DonationCampaignResponse updateCampaign(Long donationCampaignId, UpdateDonationCampaignRequest request) {
        DonationCampaign campaign = findOrThrow(donationCampaignId);
        if (campaign.getStatus() == DonationCampaign.DonationStatus.CLOSED
                || campaign.getStatus() == DonationCampaign.DonationStatus.CANCELLED) {
            throw new AppException("INVALID_CAMPAIGN_STATE",
                    "Không thể chỉnh sửa đợt đóng góp đã đóng hoặc đã hủy", HttpStatus.CONFLICT);
        }

        LocalDate nextStart = request.getStartDate() != null ? request.getStartDate() : campaign.getStartDate();
        LocalDate nextEnd = request.getEndDate() != null ? request.getEndDate() : campaign.getEndDate();
        validateDates(nextStart, nextEnd);

        if (request.getCampaignName() != null && !request.getCampaignName().isBlank()) {
            campaign.setTitle(request.getCampaignName().trim());
        }
        if (request.getDescription() != null) {
            campaign.setNotes(request.getDescription());
        }
        campaign.setStartDate(nextStart);
        campaign.setEndDate(nextEnd);
        if (request.getTargetAmount() != null) {
            campaign.setTargetAmount(request.getTargetAmount().setScale(0, RoundingMode.HALF_UP));
        }

        return toResponse(donationCampaignRepository.save(campaign));
    }

    @Override
    @Transactional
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
        return toResponse(donationCampaignRepository.save(campaign));
    }

    @Override
    @Transactional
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
        return toResponse(donationCampaignRepository.save(campaign));
    }

    @Override
    @Transactional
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
        return toResponse(donationCampaignRepository.save(campaign));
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
