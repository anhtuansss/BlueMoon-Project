package com.bluemoon.dto.household;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public class CreateHouseholdRequest {

    @NotBlank(message = "Tên hộ gia đình không được để trống")
    @Size(max = 100, message = "Tên hộ gia đình tối đa 100 ký tự")
    private String householdName;

    @Pattern(regexp = "^\\s*$|^\\s*\\+?[0-9]{8,14}\\s*$", message = "Số điện thoại không hợp lệ")
    private String contactPhone;

    @NotNull(message = "ID căn hộ không được để trống")
    private Long apartmentId;

    /** Ngày hộ bắt đầu ở căn hộ; bỏ trống là hôm nay. */
    private LocalDate startDate;

    public CreateHouseholdRequest() {}

    public String getHouseholdName() { return householdName; }
    public void setHouseholdName(String householdName) { this.householdName = householdName; }

    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }

    public Long getApartmentId() { return apartmentId; }
    public void setApartmentId(Long apartmentId) { this.apartmentId = apartmentId; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
}
