package com.bluemoon.service;

import com.bluemoon.dto.household.UpdateHouseholdRequest;
import com.bluemoon.dto.household.AddHouseholdMemberRequest;
import com.bluemoon.dto.household.CreateHouseholdRequest;
import com.bluemoon.dto.household.HouseholdDto;
import com.bluemoon.dto.household.HouseholdHistoryDto;
import com.bluemoon.dto.household.MoveOutRequest;
import com.bluemoon.dto.response.PageResponse;

public interface HouseholdService {
    PageResponse<HouseholdDto> findAll(String keyword, int page, int size);
    HouseholdDto findById(Long id);
    HouseholdDto create(CreateHouseholdRequest request);
    HouseholdDto update(Long householdId, UpdateHouseholdRequest request);
    HouseholdDto addMember(Long householdId, AddHouseholdMemberRequest request, Long recordedBy);

    /** Cả hộ chuyển đi: kết thúc liên kết căn hộ, mọi thành viên và đổi hộ sang ngừng hoạt động. */
    HouseholdDto moveOut(Long householdId, MoveOutRequest request, Long recordedBy);

    HouseholdDto removeMember(Long householdId, Long personId, MoveOutRequest request, Long recordedBy);

    HouseholdHistoryDto history(Long householdId);
}
