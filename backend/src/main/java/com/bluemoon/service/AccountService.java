package com.bluemoon.service;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;

import java.util.List;

public interface AccountService {

    Account createAccount(Long personId, String username, String rawPassword, AccountRole role, Long createdBy);

    Account getById(Long accountId);

    Account getByUsername(String username);

    Account getByPersonId(Long personId);

    List<Account> getAllAccounts();

    Account updateActiveStatus(Long accountId, boolean isActive, Long updatedBy);
}
