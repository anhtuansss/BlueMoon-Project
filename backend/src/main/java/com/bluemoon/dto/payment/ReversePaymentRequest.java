package com.bluemoon.dto.payment;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReversePaymentRequest {

    @NotBlank(message = "Lý do đảo thanh toán không được để trống")
    private String reason;
}
