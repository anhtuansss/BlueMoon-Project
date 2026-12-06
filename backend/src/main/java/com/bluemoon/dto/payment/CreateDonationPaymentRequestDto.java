package com.bluemoon.dto.payment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class CreateDonationPaymentRequestDto {

    @NotNull(message = "Số tiền đóng góp không được để trống")
    @DecimalMin(value = "1", message = "Số tiền đóng góp phải lớn hơn 0")
    private BigDecimal amount;

    /** Chỉ dùng khi BQT/NV tạo hộ. Cư dân luôn dùng căn hộ hiện tại của chính mình. */
    private Long apartmentId;
}
