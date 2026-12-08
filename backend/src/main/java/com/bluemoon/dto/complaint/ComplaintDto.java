package com.bluemoon.dto.complaint;

import com.bluemoon.entity.Complaint;

import java.time.Instant;

public record ComplaintDto(
        String complaintId,
        String title,
        String content,
        Complaint.Status status,
        String createdByName,
        String responseContent,
        String respondedByName,
        Instant respondedAt,
        Instant createdAt,
        Instant updatedAt) {

    public static ComplaintDto from(Complaint complaint) {
        return new ComplaintDto(
                String.valueOf(complaint.getId()),
                complaint.getTitle(),
                complaint.getContent(),
                complaint.getStatus(),
                complaint.getCreatedBy().getPerson().getFullName(),
                complaint.getResponseContent(),
                complaint.getRespondedBy() == null ? null : complaint.getRespondedBy().getPerson().getFullName(),
                complaint.getRespondedAt(),
                complaint.getCreatedAt(),
                complaint.getUpdatedAt());
    }
}
