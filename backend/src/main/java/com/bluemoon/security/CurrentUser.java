package com.bluemoon.security;

import com.bluemoon.entity.AccountRole;
import com.bluemoon.exception.AppException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Helper cung cấp thông tin người dùng hiện tại từ SecurityContext cho các module khác (F01).
 */
@Component
public class CurrentUser {

    public UserPrincipal getPrincipal() {
        return requirePrincipal();
    }

    public Long getAccountId() {
        return requirePrincipal().getAccountId();
    }

    public Long getPersonId() {
        return requirePrincipal().getPersonId();
    }

    public String getUsername() {
        return requirePrincipal().getUsername();
    }

    public AccountRole getRole() {
        return AccountRole.valueOf(requirePrincipal().getRole());
    }

    public boolean hasRole(AccountRole role) {
        if (role == null) {
            return false;
        }
        return role.name().equals(requirePrincipal().getRole());
    }

    public static UserPrincipal requirePrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AppException("UNAUTHORIZED", "Người dùng chưa đăng nhập", HttpStatus.UNAUTHORIZED);
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof UserPrincipal userPrincipal) {
            return userPrincipal;
        }

        throw new AppException("UNAUTHORIZED", "Thông tin xác thực không hợp lệ", HttpStatus.UNAUTHORIZED);
    }

    public static Long currentAccountId() {
        return requirePrincipal().getAccountId();
    }

    public static Long currentPersonId() {
        return requirePrincipal().getPersonId();
    }

    public static AccountRole currentRole() {
        return AccountRole.valueOf(requirePrincipal().getRole());
    }
}
