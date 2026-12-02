package com.bluemoon.dto.report;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;

/**
 * DTO tổng hợp số liệu đóng góp tự nguyện cho Module F07 (chỉ đọc/tổng hợp).
 * Đóng góp tự nguyện tuyệt đối KHÔNG có công nợ (no outstanding).
 */
public record DonationCampaignSummaryDto(
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long donationCampaignId,
        String campaignName,
        BigDecimal targetAmount,
        BigDecimal donationTotalReceived,
        long donationParticipantCount
) {}
