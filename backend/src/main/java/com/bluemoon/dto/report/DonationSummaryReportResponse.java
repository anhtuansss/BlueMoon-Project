package com.bluemoon.dto.report;

import java.math.BigDecimal;
import java.util.List;

public record DonationSummaryReportResponse(
        long campaignCount,
        BigDecimal totalTargetAmount,
        BigDecimal donationTotalReceived,
        long donationParticipantCount,
        List<DonationCampaignReportItemDto> campaigns
) {}
