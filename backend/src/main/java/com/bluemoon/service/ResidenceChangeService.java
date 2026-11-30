package com.bluemoon.service;

import com.bluemoon.dto.request.CreateResidenceChangeRequest;
import com.bluemoon.dto.request.EndResidenceChangeRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidenceChangeDto;

public interface ResidenceChangeService {

    PageResponse<ResidenceChangeDto> search(String changeType, Long personId, Long apartmentId, String keyword,
                                            int page, int size);

    /** Ghi nhận tạm trú hoặc tạm vắng. */
    ResidenceChangeDto create(CreateResidenceChangeRequest request, Long recordedBy);

    /** Bổ sung ngày kết thúc cho tạm trú/tạm vắng đang để trống. */
    ResidenceChangeDto end(Long residenceChangeId, EndResidenceChangeRequest request);
}
