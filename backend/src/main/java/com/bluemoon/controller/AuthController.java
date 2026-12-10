package com.bluemoon.controller;

import com.bluemoon.dto.account.ChangePasswordRequest;
import com.bluemoon.dto.account.ForgotPasswordRequest;
import com.bluemoon.dto.account.OtpResetPasswordRequest;
import com.bluemoon.service.PasswordResetService;
import com.bluemoon.dto.request.LoginRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.LoginResponse;
import com.bluemoon.dto.response.UserInfoDto;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    public AuthController(AuthService authService, PasswordResetService passwordResetService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
    }

    /** Gửi OTP tới email của hồ sơ. Luôn trả cùng một thông báo để không lộ tài khoản nào tồn tại. */
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.requestOtp(request.getUsername());
        return ResponseEntity.ok(ApiResponse.success(
                "Nếu tài khoản có email đã đăng ký, mã OTP đã được gửi tới email đó", null));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(@Valid @RequestBody OtpResetPasswordRequest request) {
        passwordResetService.resetPassword(request.getUsername(), request.getOtp(), request.getNewPassword());
        return ResponseEntity.ok(ApiResponse.success("Đặt lại mật khẩu thành công", null));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", response));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<String>> logout(@RequestHeader(value = "Authorization", required = false) String bearerToken) {
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            authService.logout(bearerToken.substring(7));
        }
        return ResponseEntity.ok(ApiResponse.success("Đăng xuất thành công", null));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserInfoDto>> getCurrentUser(@AuthenticationPrincipal UserPrincipal currentUser) {
        if (currentUser == null) {
            return ResponseEntity.status(401).body(ApiResponse.error(401, "Chưa xác thực"));
        }
        UserInfoDto userInfo = authService.getCurrentUser(currentUser.getAccountId());
        return ResponseEntity.ok(ApiResponse.success(userInfo));
    }

    @PostMapping("/change-password")
    @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @Valid @RequestBody ChangePasswordRequest request) {
        if (currentUser == null) {
            return ResponseEntity.status(401).body(ApiResponse.error(401, "Chưa xác thực"));
        }
        authService.changePassword(currentUser.getAccountId(), request);
        return ResponseEntity.ok(ApiResponse.success("Đổi mật khẩu thành công", null));
    }
}
