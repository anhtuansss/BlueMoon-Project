package com.bluemoon.service.impl;

import com.bluemoon.dto.account.AccountResponse;
import com.bluemoon.dto.account.CreateAccountRequest;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.PersonRepository;
import com.bluemoon.service.AccountService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
    @Transactional(rollbackFor = Exception.class)
    public AccountResponse createAccount(CreateAccountRequest request, Long createdBy) {
        Account saved = createAccount(
                request.getPersonId(),
                request.getUsername(),
                request.getPassword(),
                request.getRole(),
                createdBy
        );
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Account getById(Long accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản", HttpStatus.NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public AccountResponse getAccountDetail(Long accountId) {
        return toResponse(getById(accountId));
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
    @Transactional(readOnly = true)
    public PageResponse<AccountResponse> getAccounts(String keyword, AccountRole role, Boolean isActive, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        String term = keyword != null ? keyword.trim() : "";
        PageRequest pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("accountId"))
        );
        return PageResponse.from(accountRepository.searchAccounts(term, role, isActive, pageable).map(this::toResponse));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Account updateActiveStatus(Long accountId, boolean isActive, Long updatedBy) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản", HttpStatus.NOT_FOUND));

        if (!isActive) {
            if (updatedBy != null && updatedBy.equals(accountId)) {
                throw new AppException("CANNOT_LOCK_SELF", "Không thể tự khóa tài khoản đang đăng nhập", HttpStatus.UNPROCESSABLE_ENTITY);
            }
            if (account.getRole() == AccountRole.BQT
                    && Boolean.TRUE.equals(account.getIsActive())
                    && accountRepository.countByRoleAndIsActiveTrue(AccountRole.BQT) <= 1) {
                throw new AppException("LAST_ACTIVE_BQT", "Không thể khóa tài khoản Ban quản trị hoạt động cuối cùng", HttpStatus.UNPROCESSABLE_ENTITY);
            }
        }

        account.setIsActive(isActive);
        account.setUpdatedBy(updatedBy);
        return accountRepository.save(account);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AccountResponse updateAccountStatus(Long accountId, boolean isActive, Long updatedBy) {
        return toResponse(updateActiveStatus(accountId, isActive, updatedBy));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AccountResponse updateAccountRole(Long accountId, AccountRole newRole, Long updatedBy) {
        if (newRole == null) {
            throw new AppException("INVALID_ROLE", "Vai trò tài khoản không hợp lệ", HttpStatus.BAD_REQUEST);
        }
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản", HttpStatus.NOT_FOUND));

        if (updatedBy != null && updatedBy.equals(accountId) && newRole != account.getRole()) {
            throw new AppException("CANNOT_CHANGE_OWN_ROLE", "Không thể tự thay đổi vai trò của tài khoản đang đăng nhập", HttpStatus.UNPROCESSABLE_ENTITY);
        }
        if (account.getRole() == AccountRole.BQT
                && newRole != AccountRole.BQT
                && Boolean.TRUE.equals(account.getIsActive())
                && accountRepository.countByRoleAndIsActiveTrue(AccountRole.BQT) <= 1) {
            throw new AppException("LAST_ACTIVE_BQT", "Không thể hạ vai trò của tài khoản Ban quản trị hoạt động cuối cùng", HttpStatus.UNPROCESSABLE_ENTITY);
        }

        account.setRole(newRole);
        account.setUpdatedBy(updatedBy);
        return toResponse(accountRepository.save(account));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long accountId, String newPassword, Long updatedBy) {
        if (newPassword == null || newPassword.trim().length() < 6) {
            throw new AppException("INVALID_PASSWORD", "Mật khẩu mới phải có ít nhất 6 ký tự", HttpStatus.BAD_REQUEST);
        }
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException("ACCOUNT_NOT_FOUND", "Không tìm thấy tài khoản", HttpStatus.NOT_FOUND));

        account.setPasswordHash(passwordEncoder.encode(newPassword));
        account.setUpdatedBy(updatedBy);
        accountRepository.save(account);
    }

    private AccountResponse toResponse(Account account) {
        AccountResponse dto = new AccountResponse();
        dto.setId(account.getAccountId());
        if (account.getPerson() != null) {
            dto.setPersonId(account.getPerson().getPersonId());
            dto.setFullName(account.getPerson().getFullName());
            dto.setPhone(account.getPerson().getPhone());
            dto.setEmail(account.getPerson().getEmail());
        }
        dto.setUsername(account.getUsername());
        dto.setRole(account.getRole() != null ? account.getRole().name() : null);
        dto.setIsActive(account.getIsActive());
        dto.setCreatedBy(account.getCreatedBy());
        dto.setCreatedAt(account.getCreatedAt());
        dto.setUpdatedBy(account.getUpdatedBy());
        dto.setUpdatedAt(account.getUpdatedAt());
        return dto;
    }
}
