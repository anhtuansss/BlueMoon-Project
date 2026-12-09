package com.bluemoon.dto.report;

import java.math.BigDecimal;

public record DashboardKpiSummaryDto(
        BigDecimal totalDue,
        BigDecimal totalCollected,
        BigDecimal outstanding,
        BigDecimal collectionRate,
        long paidCount,
        long unpaidCount,
        long overdueCount,
        long cancelledCount
) {}
