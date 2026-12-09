package com.bluemoon.dto.report;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CampaignFeeBreakdownDto(
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long campaignId,
        String campaignName,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long feeTypeId,
        String feeTypeName,
        String feePeriod,
        LocalDate dueDate,
        String status,
        BigDecimal totalDue,
        BigDecimal totalCollected,
        BigDecimal outstanding,
        BigDecimal collectionRate,
        long paidCount,
        long unpaidCount,
        long overdueCount
) {}
