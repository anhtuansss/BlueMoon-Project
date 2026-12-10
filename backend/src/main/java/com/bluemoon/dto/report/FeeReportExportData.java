package com.bluemoon.dto.report;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Dữ liệu cho file xuất báo cáo thu phí (Excel/PDF); tổng lấy đúng từ thống kê phí bắt buộc. */
public record FeeReportExportData(
        List<Row> rows,
        BigDecimal totalDue,
        BigDecimal totalCollected,
        BigDecimal outstanding
) {
    public record Row(
            String householdName,
            String apartmentNumber,
            String feeTypeName,
            String feePeriod,
            BigDecimal amountDue,
            String status,
            LocalDateTime paidAt
    ) {}
}
