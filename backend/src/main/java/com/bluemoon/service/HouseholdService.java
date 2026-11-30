package com.bluemoon.service;

import com.bluemoon.dto.household.AddHouseholdMemberRequest;
import com.bluemoon.dto.household.CreateHouseholdRequest;
import com.bluemoon.dto.household.HouseholdDto;
import com.bluemoon.dto.response.PageResponse;

public interface HouseholdService {
    PageResponse<HouseholdDto> findAll(String keyword, int page, int size);
    HouseholdDto findById(Long id);
    HouseholdDto create(CreateHouseholdRequest request);
    HouseholdDto addMember(Long householdId, AddHouseholdMemberRequest request);
}
