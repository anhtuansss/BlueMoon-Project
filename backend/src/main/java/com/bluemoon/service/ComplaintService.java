package com.bluemoon.service;

import com.bluemoon.dto.complaint.ComplaintDto;
import com.bluemoon.dto.complaint.CreateComplaintRequest;
import com.bluemoon.dto.complaint.UpdateComplaintRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.Complaint;
import com.bluemoon.security.UserPrincipal;

/** F09 — cư dân gửi/theo dõi khiếu nại của mình; BQT/NV xử lý và phản hồi. */
public interface ComplaintService {

    ComplaintDto create(CreateComplaintRequest request, UserPrincipal user);

    PageResponse<ComplaintDto> search(UserPrincipal user, Complaint.Status status, String keyword, int page, int size);

    ComplaintDto getById(Long id, UserPrincipal user);

    ComplaintDto update(Long id, UpdateComplaintRequest request, UserPrincipal user);
}
