package com.bluemoon.controller;

import com.bluemoon.dto.account.AccountResponse;
import com.bluemoon.dto.account.CreateAccountRequest;
import com.bluemoon.dto.account.ResetPasswordRequest;
import com.bluemoon.dto.account.UpdateAccountRoleRequest;
import com.bluemoon.dto.account.UpdateAccountStatusRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller quản lý tài khoản (F01 - Nguyên). Chỉ BQT có quyền truy cập.
 */
@RestController
@RequestMapping("/api/v1/accounts")
@PreAuthorize("hasRole('BQT')")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<AccountResponse>>> getAccounts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) AccountRole role,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(
                accountService.getAccounts(keyword, role, isActive, page, size)));
    }

    @GetMapping("/{accountId}")
    public ResponseEntity<ApiResponse<AccountResponse>> getAccountById(@PathVariable Long accountId) {
        return ResponseEntity.ok(ApiResponse.success(accountService.getAccountDetail(accountId)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AccountResponse>> createAccount(
            @Valid @RequestBody CreateAccountRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        AccountResponse created = accountService.createAccount(request, currentUser.getAccountId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(created));
    }

    @PatchMapping("/{accountId}/status")
    public ResponseEntity<ApiResponse<AccountResponse>> updateStatus(
            @PathVariable Long accountId,
            @Valid @RequestBody UpdateAccountStatusRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        AccountResponse updated = accountService.updateAccountStatus(
                accountId, request.getIsActive(), currentUser.getAccountId());
        return ResponseEntity.ok(ApiResponse.success("Cập nhật trạng thái tài khoản thành công", updated));
    }

    @PatchMapping("/{accountId}/role")
    public ResponseEntity<ApiResponse<AccountResponse>> updateRole(
            @PathVariable Long accountId,
            @Valid @RequestBody UpdateAccountRoleRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        AccountResponse updated = accountService.updateAccountRole(
                accountId, request.getRole(), currentUser.getAccountId());
        return ResponseEntity.ok(ApiResponse.success("Cập nhật vai trò tài khoản thành công", updated));
    }

    @PostMapping("/{accountId}/reset-password")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @PathVariable Long accountId,
            @Valid @RequestBody ResetPasswordRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        accountService.resetPassword(accountId, request.getNewPassword(), currentUser.getAccountId());
        return ResponseEntity.ok(ApiResponse.success("Đặt lại mật khẩu thành công", null));
    }
}
