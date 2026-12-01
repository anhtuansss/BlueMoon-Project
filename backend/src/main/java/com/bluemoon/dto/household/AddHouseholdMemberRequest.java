package com.bluemoon.dto.household;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public class AddHouseholdMemberRequest {

    @NotNull(message = "ID cư dân không được để trống")
    private Long personId;

    /** Ngày bắt đầu cư trú; bỏ trống là hôm nay. */
    private LocalDate startDate;

    public AddHouseholdMemberRequest() {}

    public AddHouseholdMemberRequest(Long personId, LocalDate startDate) {
        this.personId = personId;
        this.startDate = startDate;
    }

    public Long getPersonId() { return personId; }
    public void setPersonId(Long personId) { this.personId = personId; }

    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
}
