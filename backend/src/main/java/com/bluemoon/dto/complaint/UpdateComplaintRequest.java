package com.bluemoon.dto.complaint;

import com.bluemoon.entity.Complaint;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateComplaintRequest(
        @NotNull(message = "Trạng thái không được để trống")
        Complaint.Status status,

        @Size(max = 5000, message = "Phản hồi tối đa 5000 ký tự")
        String responseContent) {
}
