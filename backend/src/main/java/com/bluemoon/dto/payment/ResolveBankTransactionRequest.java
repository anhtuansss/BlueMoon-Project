package com.bluemoon.dto.payment;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResolveBankTransactionRequest {

    /** Yêu cầu thanh toán (QR) mà giao dịch ngân hàng này thực sự thuộc về. */
    @NotNull(message = "paymentRequestId không được để trống")
    private Long paymentRequestId;

    private String note;
}
