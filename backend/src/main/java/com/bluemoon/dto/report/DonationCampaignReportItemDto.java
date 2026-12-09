package com.bluemoon.dto.report;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DonationCampaignReportItemDto(
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long donationCampaignId,
        String campaignName,
        String status,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal targetAmount,
        BigDecimal donationTotalReceived,
        long donationParticipantCount,
        BigDecimal progressPercent
) {}
