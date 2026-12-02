package com.bluemoon.dto.report;

import java.math.BigDecimal;

/**
 * DTO tổng hợp số liệu phí bắt buộc cho Module F07 (chỉ đọc/tổng hợp).
 * Công thức chuẩn theo API_CONTRACT.md §4.4:
 * - totalDue: tổng amountDue của nghĩa vụ không bị hủy thuộc đợt thu không bị hủy.
 * - totalCollected: tổng Payment CONFIRMED (loại bỏ REVERSED).
 * - outstanding = totalDue - totalCollected.
 */
public record MandatoryFeeSummaryDto(
        BigDecimal totalDue,
        BigDecimal totalCollected,
        BigDecimal outstanding,
        long paidCount,
        long unpaidCount,
        long overdueCount,
        long cancelledCount
) {}
