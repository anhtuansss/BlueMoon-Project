package com.bluemoon.dto.report;

import java.math.BigDecimal;
import java.util.List;

public record DashboardReportResponse(
        long totalApartments,
        long activeApartments,
        long inactiveApartments,
        long totalResidents,
        long openCampaignCount,
        long activeDonationCampaignCount,
        DashboardKpiSummaryDto mandatorySummary,
        BigDecimal donationTotalReceived,
        long donationParticipantCount,
        List<PeriodFeeBreakdownDto> byPeriod,
        List<CampaignFeeBreakdownDto> recentCampaigns
) {}
