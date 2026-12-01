package com.bluemoon.controller;

import com.bluemoon.dto.household.ApartmentHouseholdPeriodDto;
import java.util.List;
import com.bluemoon.dto.request.CreateApartmentRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.ApartmentDto;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidentDto;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ApartmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller cho Quản lý căn hộ (F02 - Thành).
 */
@RestController
@RequestMapping("/api/v1/apartments")
public class ApartmentController {

    private final ApartmentService apartmentService;

    public ApartmentController(ApartmentService apartmentService) {
        this.apartmentService = apartmentService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PageResponse<ApartmentDto>>> getApartments(
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer) {
        return ResponseEntity.ok(ApiResponse.success(
                apartmentService.getApartments(viewer, isActive, keyword, page, size)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<ApartmentDto>> getApartmentById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal viewer) {
        return ResponseEntity.ok(ApiResponse.success(apartmentService.getApartmentById(viewer, id)));
    }

    @GetMapping("/{id}/residents")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<PageResponse<ResidentDto>>> getApartmentResidents(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal viewer) {
        return ResponseEntity.ok(ApiResponse.success(
                apartmentService.getCurrentResidents(viewer, id, page, size)));
    }

    @GetMapping("/{id}/households")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<List<ApartmentHouseholdPeriodDto>>> getApartmentHouseholds(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(apartmentService.getHouseholdHistory(id)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<ApartmentDto>> createApartment(@Valid @RequestBody CreateApartmentRequest request) {
        ApartmentDto result = apartmentService.createApartment(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(result));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<ApartmentDto>> updateApartment(
            @PathVariable Long id,
            @Valid @RequestBody CreateApartmentRequest request) {
        ApartmentDto result = apartmentService.updateApartment(id, request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật căn hộ thành công", result));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<ApartmentDto>> activateApartment(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                "Kích hoạt lại căn hộ thành công", apartmentService.activateApartment(id)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<Void>> deactivateApartment(@PathVariable Long id) {
        apartmentService.deactivateApartment(id);
        return ResponseEntity.ok(ApiResponse.success("Ngừng hoạt động căn hộ thành công", null));
    }
}
