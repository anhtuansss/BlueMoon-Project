package com.bluemoon.service;

import com.bluemoon.dto.request.CreateResidentRequest;
import com.bluemoon.dto.request.UpdateResidentRequest;
import com.bluemoon.dto.response.MyResidenceDto;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentDto;
import com.bluemoon.security.UserPrincipal;

public interface ResidentService {
    PageResponse<ResidentDto> getResidents(String keyword, int page, int size);
    ResidentDto getResidentById(UserPrincipal viewer, Long id);
    ResidentDto createResident(CreateResidentRequest request);
    ResidentDto updateResident(UserPrincipal viewer, Long id, UpdateResidentRequest request);
    MyResidenceDto getMyResidence(Long accountId);
}
