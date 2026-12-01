package com.bluemoon.dto.household;

import java.time.LocalDate;
import java.util.List;

/** Lịch sử căn hộ và thành viên của một hộ; endDate = null là đang hiệu lực. */
public record HouseholdHistoryDto(List<ApartmentPeriod> apartments, List<MemberPeriod> members) {

    public record ApartmentPeriod(String apartmentId, String apartmentNumber, LocalDate startDate, LocalDate endDate) {}

    public record MemberPeriod(String personId, String fullName, LocalDate startDate, LocalDate endDate) {}
}
