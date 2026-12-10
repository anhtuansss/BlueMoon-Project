package com.bluemoon.controller;

import com.bluemoon.config.SecurityConfig;
import com.bluemoon.dto.account.AccountResponse;
import com.bluemoon.dto.response.PageResponse;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.exception.GlobalExceptionHandler;
import com.bluemoon.security.JwtAuthenticationFilter;
import com.bluemoon.security.JwtTokenProvider;
import com.bluemoon.security.TokenBlacklistService;
import com.bluemoon.security.UserPrincipal;
import com.bluemoon.service.AccountService;
import com.bluemoon.service.AuthService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AccountController.class, AuthController.class})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtTokenProvider.class,
        TokenBlacklistService.class,
        GlobalExceptionHandler.class
})
class AccountControllerWebTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private AccountService accountService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private com.bluemoon.service.PasswordResetService passwordResetService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(springSecurityFilterChain)
                .build();
    }

    private String tokenFor(Long id, String role) {
        return jwtTokenProvider.generateToken(new UserPrincipal(id, id * 10, role.toLowerCase(), "", role));
    }

    @Test
    void accountsEndpoints_shouldRequireBqtRole() throws Exception {
        String nvToken = tokenFor(2L, "NV");
        String residentToken = tokenFor(3L, "RESIDENT");

        mockMvc.perform(get("/api/v1/accounts"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code", is("UNAUTHORIZED")));

        mockMvc.perform(get("/api/v1/accounts")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code", is("FORBIDDEN")));

        // NV không được tự nâng quyền: chỉ tạo được role RESIDENT
        mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + nvToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"personId\":10,\"username\":\"new.admin\",\"password\":\"secret123\",\"role\":\"BQT\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code", is("ROLE_FORBIDDEN")));

        mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + nvToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"personId\":10,\"username\":\"new.resident\",\"password\":\"secret123\",\"role\":\"RESIDENT\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"personId\":10,\"username\":\"new.user\",\"password\":\"secret123\",\"role\":\"RESIDENT\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code", is("FORBIDDEN")));

        mockMvc.perform(patch("/api/v1/accounts/3/status")
                        .header("Authorization", "Bearer " + nvToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":false}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/accounts/3/role")
                        .header("Authorization", "Bearer " + nvToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"BQT\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void bqtCanListCreateUpdateStatusAndRole() throws Exception {
        String bqtToken = tokenFor(1L, "BQT");

        AccountResponse acc = new AccountResponse();
        acc.setId(5L);
        acc.setPersonId(50L);
        acc.setUsername("nv.minh");
        acc.setFullName("Nguyễn Minh");
        acc.setRole("NV");
        acc.setIsActive(true);

        when(accountService.getAccounts(any(), any(), any(), eq(0), eq(20)))
                .thenReturn(new PageResponse<>(List.of(acc), 0, 20, 1L, 1));
        when(accountService.createAccount(any(), eq(1L))).thenReturn(acc);
        when(accountService.updateAccountStatus(eq(5L), eq(false), eq(1L))).thenReturn(acc);
        when(accountService.updateAccountRole(eq(5L), eq(AccountRole.BQT), eq(1L))).thenReturn(acc);

        mockMvc.perform(get("/api/v1/accounts")
                        .header("Authorization", "Bearer " + bqtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id", is("5")))
                .andExpect(jsonPath("$.data.items[0].personId", is("50")))
                .andExpect(jsonPath("$.data.items[0].username", is("nv.minh")));

        mockMvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + bqtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"personId\":\"50\",\"username\":\"nv.minh\",\"password\":\"secret123\",\"role\":\"NV\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id", is("5")))
                .andExpect(jsonPath("$.data.role", is("NV")));

        mockMvc.perform(patch("/api/v1/accounts/5/status")
                        .header("Authorization", "Bearer " + bqtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isActive\":false}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/v1/accounts/5/role")
                        .header("Authorization", "Bearer " + bqtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"BQT\"}"))
                .andExpect(status().isOk());

        // BQT/NV không đặt lại mật khẩu hộ: cư dân tự đổi hoặc tự quên mật khẩu bằng OTP
        mockMvc.perform(post("/api/v1/accounts/5/reset-password")
                        .header("Authorization", "Bearer " + bqtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"newsecret123\"}"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void changePassword_shouldAllowAuthenticatedUsersAndRejectUnauthenticated() throws Exception {
        mockMvc.perform(post("/api/v1/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"oldpass\",\"newPassword\":\"newpass123\"}"))
                .andExpect(status().isUnauthorized());

        String residentToken = tokenFor(3L, "RESIDENT");
        doNothing().when(authService).changePassword(eq(3L), any());

        mockMvc.perform(post("/api/v1/auth/change-password")
                        .header("Authorization", "Bearer " + residentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"oldpass\",\"newPassword\":\"newpass123\"}"))
                .andExpect(status().isOk());
    }
}
