package com.bluemoon.dto.request;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record EndResidenceChangeRequest(
        @NotNull(message = "Ngày kết thúc không được để trống") LocalDate effectiveTo
) {}
