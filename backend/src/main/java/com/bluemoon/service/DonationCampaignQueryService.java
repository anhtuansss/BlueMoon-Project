package com.bluemoon.service;

import com.bluemoon.dto.fee.DonationCampaignResponse;

/**
 * Hợp đồng nội bộ do Module F05 cung cấp cho F06/F07 để kiểm tra đợt đóng góp tự nguyện
 * đang mở nhận đóng góp (ACTIVE) trước khi tạo QR hoặc ghi nhận tiền đóng góp.
 */
public interface DonationCampaignQueryService {
    DonationCampaignResponse getActiveDonationCampaign(Long donationCampaignId);
}
