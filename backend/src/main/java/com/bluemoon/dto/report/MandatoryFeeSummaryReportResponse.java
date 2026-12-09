package com.bluemoon.dto.report;

import java.math.BigDecimal;
import java.util.List;

public record MandatoryFeeSummaryReportResponse(
        BigDecimal totalDue,
        BigDecimal totalCollected,
        BigDecimal outstanding,
        BigDecimal collectionRate,
        long paidCount,
        long unpaidCount,
        long overdueCount,
        long cancelledCount,
        List<PeriodFeeBreakdownDto> byPeriod,
        List<CampaignFeeBreakdownDto> byCampaign,
        List<ApartmentFeeBreakdownDto> byApartment
) {}
