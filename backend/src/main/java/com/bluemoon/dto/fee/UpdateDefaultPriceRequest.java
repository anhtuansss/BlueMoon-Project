package com.bluemoon.dto.fee;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public class UpdateDefaultPriceRequest {

    @NotNull(message = "defaultUnitPrice không được để trống")
    @DecimalMin(value = "0.00", message = "defaultUnitPrice phải lớn hơn hoặc bằng 0")
    private BigDecimal defaultUnitPrice;

    public UpdateDefaultPriceRequest() {}

    public UpdateDefaultPriceRequest(BigDecimal defaultUnitPrice) {
        this.defaultUnitPrice = defaultUnitPrice;
    }

    public BigDecimal getDefaultUnitPrice() { return defaultUnitPrice; }
    public void setDefaultUnitPrice(BigDecimal defaultUnitPrice) { this.defaultUnitPrice = defaultUnitPrice; }
}
