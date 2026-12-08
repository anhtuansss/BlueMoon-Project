package com.bluemoon.service;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.PersonRepository;
import com.bluemoon.service.impl.AccountServiceImpl;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private PersonRepository personRepository;

    private PasswordEncoder passwordEncoder;
    private AccountService accountService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        accountService = new AccountServiceImpl(accountRepository, personRepository, passwordEncoder);
    }

    @Test
    void createAccount_shouldLinkExistingPersonAndEncodePassword() {
        Person existingPerson = new Person("Nguyễn Văn A", "0901234567", "a@bluemoon.vn", "001200000001");
        existingPerson.setPersonId(10L);

        when(accountRepository.existsByUsername("bqt.vana")).thenReturn(false);
        when(personRepository.findById(10L)).thenReturn(Optional.of(existingPerson));
        when(accountRepository.existsByPerson_PersonId(10L)).thenReturn(false);
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> {
            Account saved = invocation.getArgument(0);
            saved.setAccountId(1L);
            return saved;
        });

        Account created = accountService.createAccount(10L, "bqt.vana", "bluemoon26", AccountRole.BQT, null);

        assertNotNull(created);
        assertEquals(1L, created.getAccountId());
        assertEquals("bqt.vana", created.getUsername());
        assertEquals(AccountRole.BQT, created.getRole());
        assertTrue(created.getIsActive());
        assertEquals(existingPerson, created.getPerson());
        assertTrue(passwordEncoder.matches("bluemoon26", created.getPasswordHash()));
        assertNotEquals("bluemoon26", created.getPasswordHash());

        // Đảm bảo F01 không tự tạo/lưu Person
        verify(personRepository, never()).save(any(Person.class));
    }

    @Test
    void createAccount_shouldFailWhenPersonDoesNotExist() {
        when(accountRepository.existsByUsername("nv.binh")).thenReturn(false);
        when(personRepository.findById(999L)).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () ->
                accountService.createAccount(999L, "nv.binh", "secret123", AccountRole.NV, 1L));

        assertEquals("PERSON_NOT_FOUND", ex.getErrorCode());
        verify(accountRepository, never()).save(any(Account.class));
        verify(personRepository, never()).save(any(Person.class));
    }

    @Test
    void createAccount_shouldFailWhenPersonAlreadyHasAccount() {
        Person existingPerson = new Person("Lê Thị Hoa", "0902222333", "hoa@bluemoon.vn", "001200000002");
        existingPerson.setPersonId(20L);

        when(accountRepository.existsByUsername("resident.hoa")).thenReturn(false);
        when(personRepository.findById(20L)).thenReturn(Optional.of(existingPerson));
        when(accountRepository.existsByPerson_PersonId(20L)).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () ->
                accountService.createAccount(20L, "resident.hoa", "secret123", AccountRole.RESIDENT, 1L));

        assertEquals("PERSON_ALREADY_HAS_ACCOUNT", ex.getErrorCode());
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void createAccount_shouldFailWhenUsernameAlreadyExists() {
        when(accountRepository.existsByUsername("resident.hoa")).thenReturn(true);

        AppException ex = assertThrows(AppException.class, () ->
                accountService.createAccount(20L, "resident.hoa", "secret123", AccountRole.RESIDENT, 1L));

        assertEquals("USERNAME_ALREADY_EXISTS", ex.getErrorCode());
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void updateActiveStatus_shouldToggleIsActiveAndSetUpdatedBy() {
        Account account = new Account();
        account.setAccountId(5L);
        account.setUsername("nv.test");
        account.setRole(AccountRole.NV);
        account.setIsActive(true);

        when(accountRepository.findById(5L)).thenReturn(Optional.of(account));
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Account updated = accountService.updateActiveStatus(5L, false, 1L);

        assertFalse(updated.getIsActive());
        assertEquals(1L, updated.getUpdatedBy());
    }

    @Test
    void updateActiveStatus_shouldRejectLockingSelf() {
        Account self = new Account();
        self.setAccountId(1L);
        self.setUsername("bqt.admin");
        self.setRole(AccountRole.BQT);
        self.setIsActive(true);

        when(accountRepository.findById(1L)).thenReturn(Optional.of(self));

        AppException ex = assertThrows(AppException.class, () ->
                accountService.updateActiveStatus(1L, false, 1L));

        assertEquals("CANNOT_LOCK_SELF", ex.getErrorCode());
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void updateActiveStatus_shouldRejectLockingLastActiveBqt() {
        Account targetBqt = new Account();
        targetBqt.setAccountId(2L);
        targetBqt.setUsername("bqt.only");
        targetBqt.setRole(AccountRole.BQT);
        targetBqt.setIsActive(true);

        when(accountRepository.findById(2L)).thenReturn(Optional.of(targetBqt));
        when(accountRepository.countByRoleAndIsActiveTrue(AccountRole.BQT)).thenReturn(1L);

        AppException ex = assertThrows(AppException.class, () ->
                accountService.updateActiveStatus(2L, false, 99L));

        assertEquals("LAST_ACTIVE_BQT", ex.getErrorCode());
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void updateAccountRole_shouldChangeRoleAndProtectOwnOrLastBqtRole() {
        Account target = new Account();
        target.setAccountId(5L);
        target.setUsername("nv.test");
        target.setRole(AccountRole.NV);
        target.setIsActive(true);

        when(accountRepository.findById(5L)).thenReturn(Optional.of(target));
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var updated = accountService.updateAccountRole(5L, AccountRole.BQT, 1L);
        assertEquals("BQT", updated.getRole());
        assertEquals(1L, updated.getUpdatedBy());

        AppException selfEx = assertThrows(AppException.class, () ->
                accountService.updateAccountRole(5L, AccountRole.RESIDENT, 5L));
        assertEquals("CANNOT_CHANGE_OWN_ROLE", selfEx.getErrorCode());

        when(accountRepository.countByRoleAndIsActiveTrue(AccountRole.BQT)).thenReturn(1L);
        AppException lastBqtEx = assertThrows(AppException.class, () ->
                accountService.updateAccountRole(5L, AccountRole.NV, 1L));
        assertEquals("LAST_ACTIVE_BQT", lastBqtEx.getErrorCode());
    }

    @Test
    void resetPassword_shouldEncodePasswordAndSetUpdatedBy() {
        Account target = new Account();
        target.setAccountId(7L);
        target.setUsername("resident.test");
        target.setRole(AccountRole.RESIDENT);
        target.setPasswordHash(passwordEncoder.encode("oldpass123"));

        when(accountRepository.findById(7L)).thenReturn(Optional.of(target));
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        accountService.resetPassword(7L, "newpass123", 1L);

        assertTrue(passwordEncoder.matches("newpass123", target.getPasswordHash()));
        assertEquals(1L, target.getUpdatedBy());
    }
}
