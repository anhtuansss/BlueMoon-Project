package com.bluemoon.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Chỉ dùng cho tạm trú và tạm vắng; chuyển đến/chuyển đi được ghi khi thay đổi thành viên hộ. */
public record CreateResidenceChangeRequest(
        @NotNull(message = "ID cư dân không được để trống") Long personId,
        @NotNull(message = "ID căn hộ không được để trống") Long apartmentId,
        @NotBlank(message = "Loại biến động không được để trống") String changeType,
        @NotNull(message = "Ngày bắt đầu không được để trống") LocalDate effectiveFrom,
        LocalDate effectiveTo,
        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự") String notes
) {}
