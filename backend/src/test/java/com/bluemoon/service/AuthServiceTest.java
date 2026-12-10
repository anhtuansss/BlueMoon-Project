package com.bluemoon.service;

import com.bluemoon.dto.account.ChangePasswordRequest;
import com.bluemoon.dto.request.LoginRequest;
import com.bluemoon.dto.response.LoginResponse;
import com.bluemoon.dto.response.UserInfoDto;
import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.security.JwtTokenProvider;
import com.bluemoon.security.LoginAttemptService;
import com.bluemoon.security.TokenBlacklistService;
import com.bluemoon.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AccountRepository accountRepository;

    private PasswordEncoder passwordEncoder;
    private JwtTokenProvider jwtTokenProvider;
    private TokenBlacklistService tokenBlacklistService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtTokenProvider = new JwtTokenProvider(
                "BlueMoonSecretKeyForJwtAuthenticationMustBeAtLeast256BitsLong",
                3600000L
        );
        tokenBlacklistService = new TokenBlacklistService();
        authService = new AuthServiceImpl(accountRepository, passwordEncoder, jwtTokenProvider, tokenBlacklistService, new LoginAttemptService());
    }

    @Test
    void login_shouldReturnJwtContainingAccountIdPersonIdAndRole() {
        Person person = new Person("Nguyễn Văn A", "0901234567", "a@bluemoon.vn", "001200000001");
        person.setPersonId(101L);

        Account account = new Account();
        account.setAccountId(1L);
        account.setPerson(person);
        account.setUsername("bqt.vana");
        account.setPasswordHash(passwordEncoder.encode("bluemoon26"));
        account.setRole(AccountRole.BQT);
        account.setIsActive(true);

        when(accountRepository.findByUsername("bqt.vana")).thenReturn(Optional.of(account));

        LoginResponse response = authService.login(new LoginRequest("bqt.vana", "bluemoon26"));

        assertNotNull(response.getToken());
        assertEquals(1L, response.getAccountId());
        assertEquals(101L, response.getPersonId());
        assertEquals("BQT", response.getRole());
        assertEquals("Nguyễn Văn A", response.getFullName());

        assertTrue(jwtTokenProvider.validateToken(response.getToken()));
        assertEquals(1L, jwtTokenProvider.getAccountIdFromToken(response.getToken()));
        assertEquals(101L, jwtTokenProvider.getPersonIdFromToken(response.getToken()));
        assertEquals("BQT", jwtTokenProvider.getRoleFromToken(response.getToken()));
        assertEquals("bqt.vana", jwtTokenProvider.getUsernameFromToken(response.getToken()));
    }

    @Test
    void login_shouldRejectInactiveAccount() {
        Person person = new Person("Trần Văn B", "0901112223", "b@bluemoon.vn", "001200000002");
        person.setPersonId(102L);

        Account account = new Account();
        account.setAccountId(2L);
        account.setPerson(person);
        account.setUsername("nv.vanb");
        account.setPasswordHash(passwordEncoder.encode("bluemoon26"));
        account.setRole(AccountRole.NV);
        account.setIsActive(false);

        when(accountRepository.findByUsername("nv.vanb")).thenReturn(Optional.of(account));

        AppException ex = assertThrows(AppException.class, () ->
                authService.login(new LoginRequest("nv.vanb", "bluemoon26")));

        assertEquals("ACCOUNT_LOCKED", ex.getErrorCode());
    }

    @Test
    void login_shouldRejectWrongPasswordAndPlaintextMatch() {
        Account account = new Account();
        account.setAccountId(3L);
        account.setUsername("resident.hoa");
        String encoded = passwordEncoder.encode("bluemoon26");
        account.setPasswordHash(encoded);
        account.setRole(AccountRole.RESIDENT);
        account.setIsActive(true);

        when(accountRepository.findByUsername("resident.hoa")).thenReturn(Optional.of(account));

        AppException wrongPassEx = assertThrows(AppException.class, () ->
                authService.login(new LoginRequest("resident.hoa", "wrongpass")));
        assertEquals("INVALID_CREDENTIALS", wrongPassEx.getErrorCode());

        // Không cho phép nhập trực tiếp chuỗi passwordHash làm mật khẩu
        AppException rawHashEx = assertThrows(AppException.class, () ->
                authService.login(new LoginRequest("resident.hoa", encoded)));
        assertEquals("INVALID_CREDENTIALS", rawHashEx.getErrorCode());
    }

    @Test
    void login_shouldLockUsernameAfterFiveWrongAttempts() {
        Account account = new Account();
        account.setAccountId(1L);
        account.setUsername("bqt.vana");
        account.setPasswordHash(passwordEncoder.encode("bluemoon26"));
        account.setRole(AccountRole.BQT);
        account.setIsActive(true);
        when(accountRepository.findByUsername("bqt.vana")).thenReturn(Optional.of(account));

        for (int i = 0; i < 5; i++) {
            AppException ex = assertThrows(AppException.class,
                    () -> authService.login(new LoginRequest("bqt.vana", "sai-mat-khau")));
            assertEquals("INVALID_CREDENTIALS", ex.getErrorCode());
        }
        // Lần thứ 6 bị khóa, kể cả khi nhập đúng mật khẩu
        AppException locked = assertThrows(AppException.class,
                () -> authService.login(new LoginRequest("bqt.vana", "bluemoon26")));
        assertEquals("TOO_MANY_LOGIN_ATTEMPTS", locked.getErrorCode());
    }

    @Test
    void logout_shouldBlacklistValidToken() {
        Person person = new Person("Lê Thị Hoa", "0903334445", "hoa@bluemoon.vn", "001200000003");
        person.setPersonId(103L);

        Account account = new Account();
        account.setAccountId(4L);
        account.setPerson(person);
        account.setUsername("resident.hoa");
        account.setPasswordHash(passwordEncoder.encode("bluemoon26"));
        account.setRole(AccountRole.RESIDENT);
        account.setIsActive(true);

        when(accountRepository.findByUsername("resident.hoa")).thenReturn(Optional.of(account));

        LoginResponse response = authService.login(new LoginRequest("resident.hoa", "bluemoon26"));
        assertFalse(tokenBlacklistService.isBlacklisted(response.getToken()));

        authService.logout(response.getToken());
        assertTrue(tokenBlacklistService.isBlacklisted(response.getToken()));
    }

    @Test
    void jwt_shouldRejectExpiredToken() {
        JwtTokenProvider expiredProvider = new JwtTokenProvider(
                "BlueMoonSecretKeyForJwtAuthenticationMustBeAtLeast256BitsLong",
                -1000L
        );

        Person person = new Person("Test", "090", "t@t.vn", "123");
        person.setPersonId(50L);
        Account account = new Account();
        account.setAccountId(5L);
        account.setPerson(person);
        account.setUsername("testuser");
        account.setPasswordHash(passwordEncoder.encode("123456"));
        account.setRole(AccountRole.RESIDENT);
        account.setIsActive(true);

        when(accountRepository.findByUsername("testuser")).thenReturn(Optional.of(account));
        AuthService expiredAuthService = new AuthServiceImpl(accountRepository, passwordEncoder, expiredProvider, tokenBlacklistService, new LoginAttemptService());

        LoginResponse response = expiredAuthService.login(new LoginRequest("testuser", "123456"));
        assertFalse(expiredProvider.validateToken(response.getToken()));
    }

    @Test
    void getCurrentUser_shouldReturnUserInfoWithoutPassword() {
        Person person = new Person("Lê Thị Hoa", "0903334445", "hoa@bluemoon.vn", "001200000003");
        person.setPersonId(103L);

        Account account = new Account();
        account.setAccountId(4L);
        account.setPerson(person);
        account.setUsername("resident.hoa");
        account.setPasswordHash(passwordEncoder.encode("bluemoon26"));
        account.setRole(AccountRole.RESIDENT);
        account.setIsActive(true);

        when(accountRepository.findById(4L)).thenReturn(Optional.of(account));

        UserInfoDto userInfo = authService.getCurrentUser(4L);
        assertEquals(4L, userInfo.getAccountId());
        assertEquals(103L, userInfo.getPersonId());
        assertEquals("resident.hoa", userInfo.getUsername());
        assertEquals("RESIDENT", userInfo.getRole());
        assertEquals("Lê Thị Hoa", userInfo.getFullName());
        assertEquals("hoa@bluemoon.vn", userInfo.getEmail());
        assertEquals("0903334445", userInfo.getPhone());
    }

    @Test
    void changePassword_shouldValidateCurrentPasswordAndEncodeNewPassword() {
        Account account = new Account();
        account.setAccountId(4L);
        account.setUsername("resident.hoa");
        account.setPasswordHash(passwordEncoder.encode("bluemoon26"));
        account.setRole(AccountRole.RESIDENT);
        account.setIsActive(true);

        when(accountRepository.findById(4L)).thenReturn(Optional.of(account));
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ChangePasswordRequest wrongCurrent = new ChangePasswordRequest();
        wrongCurrent.setCurrentPassword("wrongpass");
        wrongCurrent.setNewPassword("newpass26");

        AppException wrongEx = assertThrows(AppException.class, () ->
                authService.changePassword(4L, wrongCurrent));
        assertEquals("INVALID_CURRENT_PASSWORD", wrongEx.getErrorCode());
        verify(accountRepository, never()).save(any(Account.class));

        ChangePasswordRequest samePass = new ChangePasswordRequest();
        samePass.setCurrentPassword("bluemoon26");
        samePass.setNewPassword("bluemoon26");

        AppException sameEx = assertThrows(AppException.class, () ->
                authService.changePassword(4L, samePass));
        assertEquals("PASSWORD_UNCHANGED", sameEx.getErrorCode());

        ChangePasswordRequest valid = new ChangePasswordRequest();
        valid.setCurrentPassword("bluemoon26");
        valid.setNewPassword("newpass26");

        authService.changePassword(4L, valid);
        assertTrue(passwordEncoder.matches("newpass26", account.getPasswordHash()));
        assertEquals(4L, account.getUpdatedBy());
    }
}
