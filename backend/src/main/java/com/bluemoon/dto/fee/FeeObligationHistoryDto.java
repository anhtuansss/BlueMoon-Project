package com.bluemoon.dto.fee;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Một lần điều chỉnh nghĩa vụ phí, đọc từ bảng FeeObligationHistory. */
public record FeeObligationHistoryDto(
        String id,
        String obligationId,
        BigDecimal oldAmountDue,
        BigDecimal newAmountDue,
        BigDecimal oldUnitPrice,
        BigDecimal newUnitPrice,
        String reason,
        String changedBy,
        String changedByUsername,
        LocalDateTime changedAt,
        String resolutionStatus) {
}
