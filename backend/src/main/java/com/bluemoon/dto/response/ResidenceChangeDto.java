package com.bluemoon.dto.response;

import java.time.LocalDate;
import java.time.Instant;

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
        Instant recordedAt
) {}
