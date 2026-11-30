package com.bluemoon.controller;

import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.MyResidenceDto;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.ResidentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Hồ sơ và nơi ở của chính cư dân đang đăng nhập (F03 - Thành).
 */
@RestController
@RequestMapping("/api/v1/me")
public class MyResidenceController {

    private final ResidentService residentService;

    public MyResidenceController(ResidentService residentService) {
        this.residentService = residentService;
    }

    @GetMapping("/residence")
    @PreAuthorize("hasRole('RESIDENT')")
    public ResponseEntity<ApiResponse<MyResidenceDto>> getMyResidence(
            @AuthenticationPrincipal UserPrincipal viewer) {
        return ResponseEntity.ok(ApiResponse.success(residentService.getMyResidence(viewer.getAccountId())));
    }
}
