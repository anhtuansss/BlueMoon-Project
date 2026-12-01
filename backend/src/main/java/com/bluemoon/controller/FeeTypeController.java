package com.bluemoon.controller;

import com.bluemoon.dto.fee.FeeTypeDto;
import com.bluemoon.dto.fee.UpdateDefaultPriceRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.service.FeeTypeService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Controller quản lý Danh mục Loại phí bắt buộc và Đơn giá mặc định (Module F05 - Long - W1-10).
 * Quyền hạn:
 * - BQT, NV: Tra cứu danh sách và chi tiết loại phí.
 * - Chỉ BQT: Cập nhật đơn giá mặc định (snapshot của các đợt thu đã tạo giữ nguyên).
 */
@RestController
@RequestMapping("/api/v1/fee-types")
public class FeeTypeController {

    private final FeeTypeService feeTypeService;

    public FeeTypeController(FeeTypeService feeTypeService) {
        this.feeTypeService = feeTypeService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<List<FeeTypeDto>>> getFeeTypes(
            @RequestParam(defaultValue = "false") boolean includeInactive
    ) {
        List<FeeTypeDto> feeTypes = includeInactive
                ? feeTypeService.getAllFeeTypes()
                : feeTypeService.getActiveFeeTypes();
        return ResponseEntity.ok(ApiResponse.success(feeTypes));
    }

    @GetMapping("/{feeTypeId}")
    @PreAuthorize("hasAnyRole('BQT', 'NV')")
    public ResponseEntity<ApiResponse<FeeTypeDto>> getFeeTypeById(@PathVariable Long feeTypeId) {
        return ResponseEntity.ok(ApiResponse.success(feeTypeService.getFeeTypeById(feeTypeId)));
    }

    @PatchMapping("/{feeTypeId}/default-price")
    @PreAuthorize("hasRole('BQT')")
    public ResponseEntity<ApiResponse<FeeTypeDto>> updateDefaultUnitPrice(
            @PathVariable Long feeTypeId,
            @Valid @RequestBody UpdateDefaultPriceRequest request
    ) {
        FeeTypeDto updated = feeTypeService.updateDefaultUnitPrice(feeTypeId, request.getDefaultUnitPrice());
        return ResponseEntity.ok(ApiResponse.success("Cập nhật đơn giá mặc định thành công", updated));
    }
}
