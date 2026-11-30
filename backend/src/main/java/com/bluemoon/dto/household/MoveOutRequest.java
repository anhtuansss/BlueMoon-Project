package com.bluemoon.dto.household;

import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** effectiveDate: ngày chuyển đi, bỏ trống là hôm nay. */
public record MoveOutRequest(
        LocalDate effectiveDate,
        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự") String notes
) {}
