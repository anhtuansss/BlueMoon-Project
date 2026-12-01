package com.bluemoon.controller;

import com.bluemoon.dto.request.CreateResidentRequest;
import com.bluemoon.dto.request.UpdateResidentRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentDto;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ResidentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller cho Quản lý cư dân (F03 - Thành).
 */
@RestController
@RequestMapping("/api/v1/residents")
public class ResidentController {

    private final ResidentService residentService;

    public ResidentController(ResidentService residentService) {
        this.residentService = residentService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<PageResponse<ResidentDto>>> getResidents(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success(residentService.getResidents(keyword, page, size)));
    }

    @GetMapping("/{personId}")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<ResidentDto>> getResidentById(
            @PathVariable Long personId,
            @AuthenticationPrincipal UserPrincipal viewer) {
        return ResponseEntity.ok(ApiResponse.success(residentService.getResidentById(viewer, personId)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<ResidentDto>> createResident(@Valid @RequestBody CreateResidentRequest request) {
        ResidentDto created = residentService.createResident(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(created));
    }

    @PatchMapping("/{personId}")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<ResidentDto>> updateResident(
            @PathVariable Long personId,
            @Valid @RequestBody UpdateResidentRequest request,
            @AuthenticationPrincipal UserPrincipal viewer) {
        return ResponseEntity.ok(ApiResponse.success(
                residentService.updateResident(viewer, personId, request)));
    }
}
