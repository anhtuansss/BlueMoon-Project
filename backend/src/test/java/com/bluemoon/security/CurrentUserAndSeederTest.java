package com.bluemoon.security;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.entity.Person;
import com.bluemoon.exception.AppException;
import com.bluemoon.repository.AccountRepository;
import com.bluemoon.repository.PersonRepository;
import com.bluemoon.seed.AccountDataSeeder;
import com.bluemoon.service.AccountService;
import com.bluemoon.service.impl.AccountServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CurrentUserAndSeederTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private PersonRepository personRepository;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void currentUser_shouldExposeAccountIdPersonIdAndRoleForOtherModules() {
        UserPrincipal principal = new UserPrincipal(12L, 34L, "resident.lehoa", "", "RESIDENT");
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);

        CurrentUser currentUser = new CurrentUser();

        assertEquals(12L, currentUser.getAccountId());
        assertEquals(34L, currentUser.getPersonId());
        assertEquals(AccountRole.RESIDENT, currentUser.getRole());
        assertEquals("resident.lehoa", currentUser.getUsername());
        assertTrue(currentUser.hasRole(AccountRole.RESIDENT));
        assertFalse(currentUser.hasRole(AccountRole.BQT));

        // Kiểm tra cả static helper
        assertEquals(12L, CurrentUser.currentAccountId());
        assertEquals(34L, CurrentUser.currentPersonId());
        assertEquals(AccountRole.RESIDENT, CurrentUser.currentRole());
    }

    @Test
    void currentUser_shouldThrowUnauthorizedWhenNotAuthenticated() {
        SecurityContextHolder.clearContext();
        CurrentUser currentUser = new CurrentUser();

        AppException ex = assertThrows(AppException.class, currentUser::getAccountId);
        assertEquals("UNAUTHORIZED", ex.getErrorCode());
    }

    @Test
    void accountDataSeeder_shouldSeedThreeRolesLinkedToExistingPersonsWithoutCreatingPerson() {
        Person p1 = new Person("Nguyễn Văn An", "0901111111", "an@bluemoon.vn", "001000000001");
        p1.setPersonId(1L);
        Person p2 = new Person("Trần Thị Bình", "0902222222", "binh@bluemoon.vn", "001000000002");
        p2.setPersonId(2L);
        Person p3 = new Person("Lê Thị Hoa", "0903333333", "hoa@bluemoon.vn", "001000000003");
        p3.setPersonId(3L);

        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        AccountService accountService = new AccountServiceImpl(accountRepository, personRepository, passwordEncoder);
        AccountDataSeeder seeder = new AccountDataSeeder(accountRepository, personRepository, accountService);

        when(personRepository.findAll()).thenReturn(List.of(p1, p2, p3));
        when(personRepository.findById(1L)).thenReturn(Optional.of(p1));
        when(personRepository.findById(2L)).thenReturn(Optional.of(p2));
        when(personRepository.findById(3L)).thenReturn(Optional.of(p3));
        when(accountRepository.existsByPerson_PersonId(anyLong())).thenReturn(false);
        when(accountRepository.existsByUsername(anyString())).thenReturn(false);
        when(accountRepository.save(any(Account.class))).thenAnswer(invocation -> invocation.getArgument(0));

        seeder.seedDemoAccounts();

        // Phải lưu đúng 3 tài khoản (BQT, NV, RESIDENT) và không bao giờ lưu Person
        verify(accountRepository, times(3)).save(any(Account.class));
        verify(personRepository, never()).save(any(Person.class));
    }

    @Test
    void accountDataSeeder_shouldNotCreatePersonWhenNoExistingPersonFound() {
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
        AccountService accountService = new AccountServiceImpl(accountRepository, personRepository, passwordEncoder);
        AccountDataSeeder seeder = new AccountDataSeeder(accountRepository, personRepository, accountService);

        when(personRepository.findAll()).thenReturn(Collections.emptyList());
        when(accountRepository.existsByUsername(anyString())).thenReturn(false);

        seeder.seedDemoAccounts();

        verify(accountRepository, never()).save(any(Account.class));
        verify(personRepository, never()).save(any(Person.class));
    }
}
