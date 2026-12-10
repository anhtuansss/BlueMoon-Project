package com.bluemoon.controller;

import com.bluemoon.dto.account.AccountResponse;
import com.bluemoon.dto.account.CreateAccountRequest;
import com.bluemoon.dto.account.UpdateAccountRoleRequest;
import com.bluemoon.dto.account.UpdateAccountStatusRequest;
import com.bluemoon.dto.response.ApiResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.exception.AppException;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Controller quản lý tài khoản (F01 - Nguyên). BQT toàn quyền; NV chỉ xem/tạo tài khoản cư dân.
 */
@RestController
@RequestMapping("/api/v1/accounts")
@PreAuthorize("hasAnyRole('BQT','NV')")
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
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        // NV chỉ xem được tài khoản cư dân
        AccountRole effectiveRole = isBqt(currentUser) ? role : AccountRole.RESIDENT;
        return ResponseEntity.ok(ApiResponse.success(
                accountService.getAccounts(keyword, effectiveRole, isActive, page, size)));
    }

    @GetMapping("/{accountId}")
    public ResponseEntity<ApiResponse<AccountResponse>> getAccountById(
            @PathVariable Long accountId,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        AccountResponse detail = accountService.getAccountDetail(accountId);
        if (!isBqt(currentUser) && !AccountRole.RESIDENT.name().equals(String.valueOf(detail.getRole()))) {
            throw new AppException("ROLE_FORBIDDEN",
                    "Nhân viên chỉ được xem tài khoản cư dân", HttpStatus.FORBIDDEN);
        }
        return ResponseEntity.ok(ApiResponse.success(detail));
    }

    /** BQT tạo mọi vai trò; NV chỉ được tạo tài khoản cư dân (mật khẩu ban đầu buộc đổi ở lần đăng nhập đầu). */
    @PostMapping
    @PreAuthorize("hasAnyRole('BQT','NV')")
    public ResponseEntity<ApiResponse<AccountResponse>> createAccount(
            @Valid @RequestBody CreateAccountRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        if (!isBqt(currentUser) && request.getRole() != AccountRole.RESIDENT) {
            throw new AppException("ROLE_FORBIDDEN",
                    "Nhân viên chỉ được tạo tài khoản cư dân", HttpStatus.FORBIDDEN);
        }
        AccountResponse created = accountService.createAccount(request, currentUser.getAccountId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(created));
    }

    @PatchMapping("/{accountId}/status")
    @PreAuthorize("hasRole('BQT')")
    public ResponseEntity<ApiResponse<AccountResponse>> updateStatus(
            @PathVariable Long accountId,
            @Valid @RequestBody UpdateAccountStatusRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        AccountResponse updated = accountService.updateAccountStatus(
                accountId, request.getIsActive(), currentUser.getAccountId());
        return ResponseEntity.ok(ApiResponse.success("Cập nhật trạng thái tài khoản thành công", updated));
    }

    @PatchMapping("/{accountId}/role")
    @PreAuthorize("hasRole('BQT')")
    public ResponseEntity<ApiResponse<AccountResponse>> updateRole(
            @PathVariable Long accountId,
            @Valid @RequestBody UpdateAccountRoleRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {
        AccountResponse updated = accountService.updateAccountRole(
                accountId, request.getRole(), currentUser.getAccountId());
        return ResponseEntity.ok(ApiResponse.success("Cập nhật vai trò tài khoản thành công", updated));
    }

    private static boolean isBqt(UserPrincipal user) {
        return "BQT".equalsIgnoreCase(user.getRole());
    }

}
