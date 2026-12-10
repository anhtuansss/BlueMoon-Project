package com.bluemoon.dto.report;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record FeeObligationReportItemDto(
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long campaignId,
        String campaignTitle,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long feeTypeId,
        String feeTypeName,
        String feePeriod,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long apartmentId,
        String apartmentNumber,
        BigDecimal areaSnapshot,
        BigDecimal unitPriceSnapshot,
        BigDecimal amountDue,
        BigDecimal paidAmount,
        BigDecimal outstandingAmount,
        LocalDate dueDate,
        String paymentStatus,
        LocalDateTime paidAt,
        LocalDateTime createdAt
) {}
