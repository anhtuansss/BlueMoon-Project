package com.bluemoon.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public class CreateApartmentRequest {

    @NotBlank(message = "Số căn hộ không được để trống")
    @Size(max = 20, message = "Số căn hộ tối đa 20 ký tự")
    private String apartmentNumber;

    @NotNull(message = "Diện tích không được để trống")
    @DecimalMin(value = "0.01", message = "Diện tích phải lớn hơn 0")
    @Digits(integer = 8, fraction = 2, message = "Diện tích tối đa 8 chữ số nguyên và 2 chữ số thập phân")
    private BigDecimal area;

    public CreateApartmentRequest() {}

    public CreateApartmentRequest(String apartmentNumber, BigDecimal area) {
        this.apartmentNumber = apartmentNumber;
        this.area = area;
    }

    public String getApartmentNumber() {
        return apartmentNumber;
    }

    public void setApartmentNumber(String apartmentNumber) {
        this.apartmentNumber = apartmentNumber;
    }

    public BigDecimal getArea() {
        return area;
    }

    public void setArea(BigDecimal area) {
        this.area = area;
    }
}
