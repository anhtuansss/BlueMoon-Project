package com.bluemoon.controller;

import com.bluemoon.dto.request.CreateResidenceChangeRequest;
import com.bluemoon.dto.request.EndResidenceChangeRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.dto.response.ResidenceChangeDto;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ResidenceChangeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller cho Biến động cư trú (F04 - Thành). Không có PUT/DELETE vì lịch sử không được ghi đè.
 */
@RestController
@RequestMapping("/api/v1/residence-changes")
@PreAuthorize("hasAnyRole('BQT', 'NV')")
public class ResidenceChangeController {

    private final ResidenceChangeService residenceChangeService;

    public ResidenceChangeController(ResidenceChangeService residenceChangeService) {
        this.residenceChangeService = residenceChangeService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<ResidenceChangeDto>>> search(
            @RequestParam(required = false) String changeType,
            @RequestParam(required = false) Long personId,
            @RequestParam(required = false) Long apartmentId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                residenceChangeService.search(changeType, personId, apartmentId, keyword, page, size)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ResidenceChangeDto>> create(
            @Valid @RequestBody CreateResidenceChangeRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        ResidenceChangeDto created = residenceChangeService.create(request, user.getAccountId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(created));
    }

    @PostMapping("/{id}/end")
    public ResponseEntity<ApiResponse<ResidenceChangeDto>> end(
            @PathVariable Long id,
            @Valid @RequestBody EndResidenceChangeRequest request) {
        return ResponseEntity.ok(ApiResponse.success(residenceChangeService.end(id, request)));
    }
}
