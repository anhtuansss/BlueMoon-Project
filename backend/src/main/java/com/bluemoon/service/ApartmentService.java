package com.bluemoon.service;

import com.bluemoon.dto.request.CreateApartmentRequest;
import com.bluemoon.dto.response.ApartmentDto;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentDto;
import com.bluemoon.security.UserPrincipal;

public interface ApartmentService {
    /** BQT/NV thấy toàn bộ; cư dân chỉ thấy căn hộ hiện tại của mình. */
    PageResponse<ApartmentDto> getApartments(UserPrincipal viewer, Boolean isActive, String keyword, int page, int size);
    ApartmentDto getApartmentById(UserPrincipal viewer, Long id);
    /** Thành viên hiện tại của hộ đang ở căn hộ. */
    PageResponse<ResidentDto> getCurrentResidents(UserPrincipal viewer, Long apartmentId, int page, int size);
    ApartmentDto createApartment(CreateApartmentRequest request);
    ApartmentDto updateApartment(Long id, CreateApartmentRequest request);
    void deactivateApartment(Long id);
}
