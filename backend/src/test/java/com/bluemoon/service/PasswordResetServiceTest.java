package com.bluemoon.service;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.entity.PasswordResetToken;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.PasswordResetTokenRepository;
import com.bluemoon.service.support.OtpMailSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {

    @Mock private AccountRepository accountRepository;
    @Mock private PasswordResetTokenRepository tokenRepository;
    @Mock private OtpMailSender mailSender;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private PasswordResetService service;
    private Account account;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(accountRepository, tokenRepository, passwordEncoder, mailSender, Runnable::run);
        Person person = new Person();
        person.setFullName("Lê Hoa");
        person.setEmail("hoa@example.com");
        account = new Account();
        account.setAccountId(3L);
        account.setUsername("resident.lehoa");
        account.setRole(AccountRole.RESIDENT);
        account.setIsActive(true);
        account.setPerson(person);
        account.setPasswordHash(passwordEncoder.encode("oldpass123"));
    }

    private PasswordResetToken tokenFor(String otp, LocalDateTime expiresAt) {
        PasswordResetToken token = new PasswordResetToken();
        token.setAccountId(3L);
        token.setOtpHash(passwordEncoder.encode(otp));
        token.setCreatedAt(LocalDateTime.now().minusMinutes(1));
        token.setExpiresAt(expiresAt);
        return token;
    }

    @Test
    void requestOtpStoresOnlyTheHashAndEmailsTheCode() {
        when(accountRepository.findByUsername("resident.lehoa")).thenReturn(Optional.of(account));
        when(tokenRepository.findByAccountIdAndUsedAtIsNull(3L)).thenReturn(List.of());

        service.requestOtp("resident.lehoa");

        ArgumentCaptor<PasswordResetToken> saved = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepository).save(saved.capture());
        ArgumentCaptor<String> otp = ArgumentCaptor.forClass(String.class);
        verify(mailSender).sendOtp(eq("hoa@example.com"), eq("Lê Hoa"), otp.capture(), anyInt());

        assertEquals(6, otp.getValue().length());
        assertNotEquals(otp.getValue(), saved.getValue().getOtpHash());
        assertTrue(passwordEncoder.matches(otp.getValue(), saved.getValue().getOtpHash()));
        assertTrue(saved.getValue().getExpiresAt().isAfter(saved.getValue().getCreatedAt()));
    }

    @Test
    void requestOtpIgnoresUnknownAccountsAndAccountsWithoutEmail() {
        when(accountRepository.findByUsername("nobody")).thenReturn(Optional.empty());
        service.requestOtp("nobody");

        account.getPerson().setEmail(" ");
        when(accountRepository.findByUsername("resident.lehoa")).thenReturn(Optional.of(account));
        service.requestOtp("resident.lehoa");

        verify(tokenRepository, never()).save(any());
        verify(mailSender, never()).sendOtp(anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    void requestOtpIsLimitedPerAccountSoOtpCannotBeBruteForcedByRerequesting() {
        when(accountRepository.findByUsername("resident.lehoa")).thenReturn(Optional.of(account));
        when(tokenRepository.countByAccountIdAndCreatedAtAfter(eq(3L), any())).thenReturn(3L);

        service.requestOtp("resident.lehoa");

        verify(tokenRepository, never()).save(any());
        verify(mailSender, never()).sendOtp(anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    void requestOtpRejectsAnotherRequestWithin60Seconds() {
        when(accountRepository.findByUsername("resident.lehoa")).thenReturn(Optional.of(account));
        PasswordResetToken recent = tokenFor("111111", LocalDateTime.now().plusMinutes(9));
        recent.setCreatedAt(LocalDateTime.now().minusSeconds(20));
        when(tokenRepository.findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDescTokenIdDesc(3L))
                .thenReturn(Optional.of(recent));

        service.requestOtp("resident.lehoa");

        verify(tokenRepository, never()).save(any());
        verify(mailSender, never()).sendOtp(anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    void correctOtpChangesPasswordAndConsumesTheToken() {
        PasswordResetToken token = tokenFor("123456", LocalDateTime.now().plusMinutes(5));
        account.setMustChangePassword(true);
        when(accountRepository.findByUsername("resident.lehoa")).thenReturn(Optional.of(account));
        when(tokenRepository.findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDescTokenIdDesc(3L))
                .thenReturn(Optional.of(token));

        service.resetPassword("resident.lehoa", "123456", "newpass123");

        assertTrue(passwordEncoder.matches("newpass123", account.getPasswordHash()));
        assertFalse(account.getMustChangePassword());
        assertNotNull(token.getUsedAt());
    }

    @Test
    void wrongOtpCountsAnAttemptAndLeavesPasswordUnchanged() {
        PasswordResetToken token = tokenFor("123456", LocalDateTime.now().plusMinutes(5));
        String oldHash = account.getPasswordHash();
        when(accountRepository.findByUsername("resident.lehoa")).thenReturn(Optional.of(account));
        when(tokenRepository.findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDescTokenIdDesc(3L))
                .thenReturn(Optional.of(token));

        AppException ex = assertThrows(AppException.class,
                () -> service.resetPassword("resident.lehoa", "000000", "newpass123"));

        assertEquals("INVALID_OTP", ex.getErrorCode());
        assertEquals(1, token.getAttemptCount());
        assertNull(token.getUsedAt());
        assertEquals(oldHash, account.getPasswordHash());
    }

    @Test
    void expiredOrExhaustedOtpIsRejectedEvenWhenCorrect() {
        PasswordResetToken expired = tokenFor("123456", LocalDateTime.now().minusSeconds(1));
        PasswordResetToken exhausted = tokenFor("123456", LocalDateTime.now().plusMinutes(5));
        exhausted.setAttemptCount(5);
        when(accountRepository.findByUsername("resident.lehoa")).thenReturn(Optional.of(account));
        when(tokenRepository.findFirstByAccountIdAndUsedAtIsNullOrderByCreatedAtDescTokenIdDesc(3L))
                .thenReturn(Optional.of(expired), Optional.of(exhausted));

        assertEquals("INVALID_OTP", assertThrows(AppException.class,
                () -> service.resetPassword("resident.lehoa", "123456", "newpass123")).getErrorCode());
        assertEquals("INVALID_OTP", assertThrows(AppException.class,
                () -> service.resetPassword("resident.lehoa", "123456", "newpass123")).getErrorCode());
        assertTrue(passwordEncoder.matches("oldpass123", account.getPasswordHash()));
    }
}
