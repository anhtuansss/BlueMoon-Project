package com.bluemoon.service.impl;

import com.bluemoon.dto.account.ChangePasswordRequest;
import com.bluemoon.dto.request.LoginRequest;
import com.bluemoon.dto.response.LoginResponse;
import com.bluemoon.dto.response.UserInfoDto;
import com.bluemoon.entity.Account;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.security.JwtTokenProvider;
import com.bluemoon.security.LoginAttemptService;
import com.bluemoon.security.TokenBlacklistService;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;

@Service
public class AuthServiceImpl implements AuthService {

    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final TokenBlacklistService tokenBlacklistService;
    private final LoginAttemptService loginAttemptService;

    public AuthServiceImpl(AccountRepository accountRepository,
                           PasswordEncoder passwordEncoder,
                           JwtTokenProvider tokenProvider,
                           TokenBlacklistService tokenBlacklistService,
                           LoginAttemptService loginAttemptService) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
        this.tokenBlacklistService = tokenBlacklistService;
        this.loginAttemptService = loginAttemptService;
    }

    @Override
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String username = request.getUsername() != null ? request.getUsername().trim() : "";
        loginAttemptService.assertNotLocked(username);

        Account account = accountRepository.findByUsername(username)
                .orElseThrow(() -> {
                    loginAttemptService.recordFailure(username);
                    return new AppException(
                            "INVALID_CREDENTIALS",
                            "Tên đăng nhập hoặc mật khẩu không chính xác",
                            HttpStatus.UNAUTHORIZED
                    );
                });

        if (!Boolean.TRUE.equals(account.getIsActive())) {
            throw new AppException(
                    "ACCOUNT_LOCKED",
                    "Tài khoản đã bị khóa hoặc ngừng hoạt động",
                    HttpStatus.FORBIDDEN
            );
        }

        if (!passwordEncoder.matches(request.getPassword(), account.getPasswordHash())) {
            loginAttemptService.recordFailure(username);
            throw new AppException(
                    "INVALID_CREDENTIALS",
                    "Tên đăng nhập hoặc mật khẩu không chính xác",
                    HttpStatus.UNAUTHORIZED
            );
        }
        loginAttemptService.recordSuccess(username);

        Long personId = account.getPerson() != null ? account.getPerson().getPersonId() : null;
        String fullName = account.getPerson() != null ? account.getPerson().getFullName() : account.getUsername();
        String roleName = account.getRole().name();

        UserPrincipal principal = new UserPrincipal(
                account.getAccountId(),
                personId,
                account.getUsername(),
                "",
                roleName
        );

        String token = tokenProvider.generateToken(principal);

        LoginResponse response = new LoginResponse(
                token,
                account.getAccountId(),
                personId,
                account.getUsername(),
                roleName,
                fullName
        );
        response.setMustChangePassword(Boolean.TRUE.equals(account.getMustChangePassword()));
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public UserInfoDto getCurrentUser(Long accountId) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException(
                        "ACCOUNT_NOT_FOUND",
                        "Không tìm thấy thông tin tài khoản",
                        HttpStatus.NOT_FOUND
                ));

        if (!Boolean.TRUE.equals(account.getIsActive())) {
            throw new AppException(
                    "ACCOUNT_LOCKED",
                    "Tài khoản đã bị khóa hoặc ngừng hoạt động",
                    HttpStatus.FORBIDDEN
            );
        }

        Long personId = account.getPerson() != null ? account.getPerson().getPersonId() : null;
        String fullName = account.getPerson() != null ? account.getPerson().getFullName() : account.getUsername();
        String email = account.getPerson() != null ? account.getPerson().getEmail() : null;
        String phone = account.getPerson() != null ? account.getPerson().getPhone() : null;

        return new UserInfoDto(
                account.getAccountId(),
                personId,
                account.getUsername(),
                account.getRole().name(),
                fullName,
                email,
                phone
        );
    }

    @Override
    public void logout(String token) {
        if (token == null || token.trim().isEmpty()) {
            return;
        }
        if (tokenProvider.validateToken(token)) {
            Date expiration = tokenProvider.getExpirationDateFromToken(token);
            tokenBlacklistService.blacklistToken(token, expiration);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long accountId, ChangePasswordRequest request) {
        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new AppException(
                        "ACCOUNT_NOT_FOUND",
                        "Không tìm thấy thông tin tài khoản",
                        HttpStatus.NOT_FOUND
                ));

        if (!Boolean.TRUE.equals(account.getIsActive())) {
            throw new AppException(
                    "ACCOUNT_LOCKED",
                    "Tài khoản đã bị khóa hoặc ngừng hoạt động",
                    HttpStatus.FORBIDDEN
            );
        }

        if (!passwordEncoder.matches(request.getCurrentPassword(), account.getPasswordHash())) {
            throw new AppException(
                    "INVALID_CURRENT_PASSWORD",
                    "Mật khẩu hiện tại không chính xác",
                    HttpStatus.BAD_REQUEST
            );
        }

        if (passwordEncoder.matches(request.getNewPassword(), account.getPasswordHash())) {
            throw new AppException(
                    "PASSWORD_UNCHANGED",
                    "Mật khẩu mới phải khác mật khẩu hiện tại",
                    HttpStatus.BAD_REQUEST
            );
        }

        account.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        account.setMustChangePassword(false);
        account.setUpdatedBy(accountId);
        accountRepository.save(account);
    }
}
