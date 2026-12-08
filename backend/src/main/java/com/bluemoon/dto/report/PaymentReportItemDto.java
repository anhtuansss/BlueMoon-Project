package com.bluemoon.dto.report;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentReportItemDto(
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
        String paymentType,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long obligationId,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long campaignId,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long feeTypeId,
        String feeTypeName,
        String feePeriod,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long donationCampaignId,
        String campaignTitle,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long apartmentId,
        String apartmentNumber,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long payerPersonId,
        BigDecimal amount,
        String paymentMethod,
        String paymentStatus,
        String paymentSource,
        LocalDateTime paidAt,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long recordedByAccountId,
        String reversalReason,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Long reversedByAccountId,
        LocalDateTime reversedAt
) {}
