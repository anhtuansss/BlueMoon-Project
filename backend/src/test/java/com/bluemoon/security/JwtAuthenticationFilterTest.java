package com.bluemoon.security;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.repository.AccountRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Bộ lọc JWT phải tra lại DB: khóa tài khoản, đổi vai trò, buộc đổi mật khẩu có hiệu lực ngay. */
class JwtAuthenticationFilterTest {

    private static final String SECRET = "unit-test-secret-key-with-more-than-32-bytes";

    private JwtTokenProvider provider;
    private AccountRepository repository;
    private JwtAuthenticationFilter filter;
    private FilterChain chain;

    @BeforeEach
    void setUp() {
        provider = new JwtTokenProvider(SECRET, 3_600_000L);
        repository = mock(AccountRepository.class);
        chain = mock(FilterChain.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<AccountRepository> repoProvider = mock(ObjectProvider.class);
        when(repoProvider.getIfAvailable()).thenReturn(repository);
        filter = new JwtAuthenticationFilter(provider, new TokenBlacklistService(), repoProvider);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private String token(String role) {
        return provider.generateToken(new UserPrincipal(7L, 70L, "user7", "", role));
    }

    private Account account(AccountRole role, boolean active, boolean mustChange) {
        Account a = new Account();
        a.setRole(role);
        a.setIsActive(active);
        a.setMustChangePassword(mustChange);
        return a;
    }

    private MockHttpServletRequest request(String uri, String token) {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", uri);
        r.addHeader("Authorization", "Bearer " + token);
        return r;
    }

    @Test
    void lockedAccountIsNotAuthenticatedEvenWithValidToken() throws Exception {
        when(repository.findById(7L)).thenReturn(Optional.of(account(AccountRole.NV, false, false)));

        filter.doFilter(request("/api/v1/accounts", token("NV")), new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(any(), any());
    }

    @Test
    void roleComesFromDatabaseNotFromToken() throws Exception {
        when(repository.findById(7L)).thenReturn(Optional.of(account(AccountRole.RESIDENT, true, false)));

        filter.doFilter(request("/api/v1/accounts", token("BQT")), new MockHttpServletResponse(), chain);

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(auth);
        assertEquals("ROLE_RESIDENT", auth.getAuthorities().iterator().next().getAuthority());
    }

    @Test
    void accountMustChangePasswordIsBlockedFromBusinessApis() throws Exception {
        when(repository.findById(7L)).thenReturn(Optional.of(account(AccountRole.RESIDENT, true, true)));
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("/api/v1/me/fee-obligations", token("RESIDENT")), response, chain);

        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("PASSWORD_CHANGE_REQUIRED"));
        verify(chain, never()).doFilter(any(), any());
    }

    @Test
    void accountMustChangePasswordCanStillUseAuthEndpoints() throws Exception {
        when(repository.findById(7L)).thenReturn(Optional.of(account(AccountRole.RESIDENT, true, true)));

        filter.doFilter(request("/api/v1/auth/change-password", token("RESIDENT")), new MockHttpServletResponse(), chain);

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(any(), any());
    }

    @Test
    void jwtSecretIsRequiredAndMustBeLongEnough() {
        assertThrows(IllegalStateException.class, () -> new JwtTokenProvider("", 1000L));
        assertThrows(IllegalStateException.class, () -> new JwtTokenProvider("short", 1000L));
    }
}
