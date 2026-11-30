package com.bluemoon.controller;

import com.bluemoon.dto.household.AddHouseholdMemberRequest;
import com.bluemoon.dto.household.CreateHouseholdRequest;
import com.bluemoon.dto.household.HouseholdDto;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.service.HouseholdService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Controller cho Quản lý hộ gia đình (F03 - Thành).
 * Cư dân xem hộ của mình qua GET /me/residence.
 */
@RestController
@RequestMapping("/api/v1/households")
@PreAuthorize("hasAnyRole('BQT', 'NV')")
public class HouseholdController {

    private final HouseholdService householdService;

    public HouseholdController(HouseholdService householdService) {
        this.householdService = householdService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<HouseholdDto>>> getHouseholds(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success(householdService.findAll(keyword, page, size)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<HouseholdDto>> getHouseholdById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(householdService.findById(id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<HouseholdDto>> createHousehold(@Valid @RequestBody CreateHouseholdRequest request) {
        HouseholdDto created = householdService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(created));
    }

    @PostMapping("/{householdId}/members")
    public ResponseEntity<ApiResponse<HouseholdDto>> addMember(
            @PathVariable Long householdId,
            @Valid @RequestBody AddHouseholdMemberRequest request) {
        HouseholdDto updated = householdService.addMember(householdId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(updated));
    }
}
