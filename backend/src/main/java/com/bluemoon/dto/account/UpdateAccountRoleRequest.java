package com.bluemoon.dto.account;

import com.bluemoon.entity.AccountRole;
import jakarta.validation.constraints.NotNull;

public class UpdateAccountRoleRequest {

    @NotNull(message = "Vai trò không được để trống")
    private AccountRole role;

    public AccountRole getRole() {
        return role;
    }

    public void setRole(AccountRole role) {
        this.role = role;
    }
}
