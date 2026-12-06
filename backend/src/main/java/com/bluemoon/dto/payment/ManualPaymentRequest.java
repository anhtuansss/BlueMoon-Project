package com.bluemoon.dto.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
public class ManualPaymentRequest {

    @NotNull(message = "Số tiền không được để trống")
    @DecimalMin(value = "1", message = "Số tiền phải lớn hơn 0")
    private BigDecimal amount;

    @NotBlank(message = "Phương thức thanh toán không được để trống (CASH, BANK_TRANSFER)")
    private String method;

    /** Bắt buộc khi ghi nhận đóng góp tự nguyện (không qua nghĩa vụ phí). */
    private Long apartmentId;
    private LocalDateTime paidAt;
    private Long payerPersonId;
}
