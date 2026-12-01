package com.bluemoon.dto.household;

import java.time.LocalDate;

/** Một giai đoạn hộ gia đình ở tại căn hộ; endDate null là đang ở. */
public record ApartmentHouseholdPeriodDto(
        String householdId,
        String householdName,
        LocalDate startDate,
        LocalDate endDate
) {}
