package com.bluemoon.dto.report;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;

public record MyFinancialSummaryResponse(
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long apartmentId,
        String apartmentNumber,
        BigDecimal totalDue,
        BigDecimal totalCollected,
        BigDecimal outstanding,
        long paidCount,
        long unpaidCount,
        long overdueCount,
        long cancelledCount,
        BigDecimal donationTotalContributed,
        long donationCampaignParticipatedCount
) {}
