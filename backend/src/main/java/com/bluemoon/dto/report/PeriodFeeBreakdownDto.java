package com.bluemoon.dto.report;

import java.math.BigDecimal;

public record PeriodFeeBreakdownDto(
        String feePeriod,
        long campaignCount,
        BigDecimal totalDue,
        BigDecimal totalCollected,
        BigDecimal outstanding,
        BigDecimal collectionRate
) {}
