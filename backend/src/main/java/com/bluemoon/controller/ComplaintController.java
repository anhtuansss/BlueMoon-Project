package com.bluemoon.controller;

import com.bluemoon.dto.complaint.ComplaintDto;
import com.bluemoon.dto.complaint.CreateComplaintRequest;
import com.bluemoon.dto.complaint.UpdateComplaintRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.Complaint;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ComplaintService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** F09 — khiếu nại. Không có DELETE: lịch sử khiếu nại được giữ lại. */
@RestController
@RequestMapping("/api/v1/complaints")
@PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
public class ComplaintController {

    private final ComplaintService complaintService;

    public ComplaintController(ComplaintService complaintService) {
        this.complaintService = complaintService;
    }

    @PostMapping
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<ApiResponse<ComplaintDto>> create(
            @Valid @RequestBody CreateComplaintRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.created(complaintService.create(request, user)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<ComplaintDto>>> search(
            @RequestParam(required = false) Complaint.Status status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(
                complaintService.search(user, status, keyword, page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ComplaintDto>> getById(
            @PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(complaintService.getById(id, user)));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<ComplaintDto>> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateComplaintRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(complaintService.update(id, request, user)));
    }
}
