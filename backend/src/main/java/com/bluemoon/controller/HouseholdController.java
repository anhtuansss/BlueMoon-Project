package com.bluemoon.controller;

import com.bluemoon.dto.household.UpdateHouseholdRequest;
import com.bluemoon.dto.household.AddHouseholdMemberRequest;
import com.bluemoon.dto.household.CreateHouseholdRequest;
import com.bluemoon.dto.household.HouseholdDto;
import com.bluemoon.dto.household.HouseholdHistoryDto;
import com.bluemoon.dto.household.MoveOutRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.HouseholdService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

    @PatchMapping("/{householdId}")
    public ResponseEntity<ApiResponse<HouseholdDto>> updateHousehold(
            @PathVariable Long householdId,
            @Valid @RequestBody UpdateHouseholdRequest request) {
        return ResponseEntity.ok(ApiResponse.success(householdService.update(householdId, request)));
    }

    @PostMapping("/{householdId}/members")
    public ResponseEntity<ApiResponse<HouseholdDto>> addMember(
            @PathVariable Long householdId,
            @Valid @RequestBody AddHouseholdMemberRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        HouseholdDto updated = householdService.addMember(householdId, request, user.getAccountId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(updated));
    }

    @PostMapping("/{householdId}/move-out")
    public ResponseEntity<ApiResponse<HouseholdDto>> moveOut(
            @PathVariable Long householdId,
            @Valid @RequestBody MoveOutRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(
                householdService.moveOut(householdId, request, user.getAccountId())));
    }

    @PostMapping("/{householdId}/members/{personId}/move-out")
    public ResponseEntity<ApiResponse<HouseholdDto>> removeMember(
            @PathVariable Long householdId,
            @PathVariable Long personId,
            @Valid @RequestBody MoveOutRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        return ResponseEntity.ok(ApiResponse.success(
                householdService.removeMember(householdId, personId, request, user.getAccountId())));
    }

    @GetMapping("/{householdId}/history")
    public ResponseEntity<ApiResponse<HouseholdHistoryDto>> history(@PathVariable Long householdId) {
        return ResponseEntity.ok(ApiResponse.success(householdService.history(householdId)));
    }
}
