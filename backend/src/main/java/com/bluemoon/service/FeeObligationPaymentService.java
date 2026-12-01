package com.bluemoon.service;

import com.bluemoon.entity.FeeObligation;

/**
 * Hợp đồng nội bộ do Module F05 cung cấp cho F06 để cập nhật trạng thái nghĩa vụ phí
 * khi thanh toán được xác nhận (CONFIRMED) hoặc bị đảo/hủy hiệu lực (REVERSED).
 * F06 không tự sửa trực tiếp Entity FeeObligation.
 */
public interface FeeObligationPaymentService {
    void markPaid(Long obligationId);
    FeeObligation.PaymentStatus recalculateAfterReversal(Long obligationId);
}
