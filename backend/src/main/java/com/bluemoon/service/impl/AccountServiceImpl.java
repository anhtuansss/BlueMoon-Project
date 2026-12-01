package com.bluemoon.service.impl;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.PersonRepository;
import com.bluemoon.service.AccountService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AccountServiceImpl implements AccountService {

    private final AccountRepository accountRepository;
    private final PersonRepository personRepository;
    private final PasswordEncoder passwordEncoder;

    public AccountServiceImpl(AccountRepository accountRepository,
                              PersonRepository personRepository,
                              PasswordEncoder passwordEncoder) {
        this.accountRepository = accountRepository;
        this.personRepository = personRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Account createAccount(Long personId, String username, String rawPassword, AccountRole role, Long createdBy) {
        if (personId == null) {
            throw new AppException("INVALID_PERSON_ID", "personId không được để trống", HttpStatus.BAD_REQUEST);
        }
        if (username == null || username.trim().isEmpty()) {
            throw new AppException("INVALID_USERNAME", "Tên đăng nhập không được để trống", HttpStatus.BAD_REQUEST);
        }
        if (rawPassword == null || rawPassword.trim().isEmpty()) {
            throw new AppException("INVALID_PASSWORD", "Mật khẩu không được để trống", HttpStatus.BAD_REQUEST);
        }
        if (role == null) {
            throw new AppException("INVALID_ROLE", "Vai trò tài khoản không hợp lệ", HttpStatus.BAD_REQUEST);
        }

        String normalizedUsername = username.trim();

        if (accountRepository.existsByUsername(normalizedUsername)) {
            throw new AppException("USERNAME_ALREADY_EXISTS", "Tên đăng nhập đã tồn tại", HttpStatus.CONFLICT);
        }

        // F01 chỉ liên kết với Person đã tồn tại (do module F03 tạo), không tự tạo Person mới
        Person person = personRepository.findById(personId)
                .orElseThrow(() -> new AppException("PERSON_NOT_FOUND", "Không tìm thấy hồ sơ Person với ID: " + personId, HttpStatus.NOT_FOUND));

        if (accountRepository.existsByPerson_PersonId(personId)) {
            throw new AppException("PERSON_ALREADY_HAS_ACCOUNT", "Person này đã có tài khoản trên hệ thống", HttpStatus.CONFLICT);
        }

        Account account = new Account();
        account.setPerson(person);
        account.setUsername(normalizedUsername);
        account.setPasswordHash(passwordEncoder.encode(rawPassword));
        account.setRole(role);
        account.setIsActive(true);
        account.setCreatedBy(createdBy);

        return accountRepository.save(account);
    }

    @Override
    @Transactional(readOnly = true)
    public Account getById(Long accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản", HttpStatus.NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public Account getByUsername(String username) {
        return accountRepository.findByUsername(username)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản", HttpStatus.NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public Account getByPersonId(Long personId) {
        return accountRepository.findByPerson_PersonId(personId)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản cho Person ID: " + personId, HttpStatus.NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Account> getAllAccounts() {
        return accountRepository.findAll();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Account updateActiveStatus(Long accountId, boolean isActive, Long updatedBy) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản", HttpStatus.NOT_FOUND));
        account.setIsActive(isActive);
        account.setUpdatedBy(updatedBy);
        return accountRepository.save(account);
    }
}
