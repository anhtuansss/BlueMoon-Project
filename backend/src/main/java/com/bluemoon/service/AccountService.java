package com.bluemoon.service;

import com.bluemoon.dto.account.AccountResponse;
import com.bluemoon.dto.account.CreateAccountRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;

import java.util.List;

public interface AccountService {

    Account createAccount(Long personId, String username, String rawPassword, AccountRole role, Long createdBy);

    AccountResponse createAccount(CreateAccountRequest request, Long createdBy);

    Account getById(Long accountId);

    AccountResponse getAccountDetail(Long accountId);

    Account getByUsername(String username);

    Account getByPersonId(Long personId);

    List<Account> getAllAccounts();

    PageResponse<AccountResponse> getAccounts(String keyword, AccountRole role, Boolean isActive, int page, int size);

    Account updateActiveStatus(Long accountId, boolean isActive, Long updatedBy);

    AccountResponse updateAccountStatus(Long accountId, boolean isActive, Long updatedBy);

    AccountResponse updateAccountRole(Long accountId, AccountRole newRole, Long updatedBy);

    void resetPassword(Long accountId, String newPassword, Long updatedBy);
}
