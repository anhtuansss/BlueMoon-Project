package com.bluemoon.dto.household;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Trường bỏ trống (null) được giữ nguyên; contactPhone rỗng nghĩa là xóa số liên hệ. */
public record UpdateHouseholdRequest(
        @Size(max = 100, message = "Tên hộ gia đình tối đa 100 ký tự")
        String householdName,
        @Pattern(regexp = "^\\s*$|^\\s*\\+?[0-9]{8,14}\\s*$", message = "Số điện thoại không hợp lệ")
        String contactPhone
) {}
