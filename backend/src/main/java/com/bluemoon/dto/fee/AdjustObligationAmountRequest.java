package com.bluemoon.dto.fee;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/** BQT điều chỉnh số tiền phải đóng của một nghĩa vụ phí (F05). */
public record AdjustObligationAmountRequest(
        @NotNull(message = "newAmountDue không được để trống")
        @DecimalMin(value = "0", message = "newAmountDue phải lớn hơn hoặc bằng 0")
        @Digits(integer = 16, fraction = 0, message = "newAmountDue phải là số nguyên")
        BigDecimal newAmountDue,

        @NotBlank(message = "Lý do điều chỉnh không được để trống")
        @Size(max = 2000, message = "Lý do điều chỉnh tối đa 2000 ký tự")
        String reason) {
}
