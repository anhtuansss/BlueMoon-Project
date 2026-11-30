package com.bluemoon.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record ResidenceChangeDto(
        String residenceChangeId,
        String personId,
        String personName,
        String apartmentId,
        String apartmentNumber,
        String changeType,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        String notes,
        String recordedBy,
        LocalDateTime recordedAt
) {}
