package com.bluemoon.security;

import com.bluemoon.config.SecurityConfig;
import com.bluemoon.controller.AuthController;
import com.bluemoon.dto.response.UserInfoDto;
import com.bluemoon.exception.GlobalExceptionHandler;
import com.bluemoon.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuthController.class, SecurityRbacTest.TestRbacController.class})
@Import({
        SecurityConfig.class,
        JwtAuthenticationFilter.class,
        JwtTokenProvider.class,
        TokenBlacklistService.class,
        CurrentUser.class,
        GlobalExceptionHandler.class,
        SecurityRbacTest.TestRbacController.class
})
class SecurityRbacTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private TokenBlacklistService tokenBlacklistService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private com.bluemoon.service.PasswordResetService passwordResetService;

    private String bqtToken;
    private String nvToken;
    private String residentToken;

    @RestController
    @RequestMapping("/api/v1/test-rbac")
    static class TestRbacController {

        private final CurrentUser currentUser;

        TestRbacController(CurrentUser currentUser) {
            this.currentUser = currentUser;
        }

        @GetMapping("/current-user")
        @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
        public String currentUserInfo() {
            return currentUser.getAccountId() + ":" + currentUser.getPersonId() + ":" + currentUser.getRole();
        }

        @GetMapping("/bqt-only")
        @PreAuthorize("hasRole('BQT')")
        public String bqtOnly() {
            return "BQT_OK";
        }

        @GetMapping("/staff")
        @PreAuthorize("hasAnyRole('BQT', 'NV')")
        public String staffOnly() {
            return "STAFF_OK";
        }

        @GetMapping("/resident-only")
        @PreAuthorize("hasRole('RESIDENT')")
        public String residentOnly() {
            return "RESIDENT_OK";
        }

        @GetMapping("/all-roles")
        @PreAuthorize("hasAnyRole('BQT', 'NV', 'RESIDENT')")
        public String allRoles() {
            return "ALL_OK";
        }
    }

    @BeforeEach
    void setUp() {
        bqtToken = jwtTokenProvider.generateToken(new UserPrincipal(1L, 10L, "bqt.user", "", "BQT"));
        nvToken = jwtTokenProvider.generateToken(new UserPrincipal(2L, 20L, "nv.user", "", "NV"));
        residentToken = jwtTokenProvider.generateToken(new UserPrincipal(3L, 30L, "resident.user", "", "RESIDENT"));
    }

    @Test
    void requestWithoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/test-rbac/all-roles"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void requestWithInvalidToken_shouldReturn401() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    void meAndLogout_shouldInvalidateTokenAfterLogout() throws Exception {
        when(authService.getCurrentUser(3L))
                .thenReturn(new UserInfoDto(3L, 30L, "resident.user", "RESIDENT", "Cư Dân A", "a@bluemoon.vn", "0901"));

        doAnswer(invocation -> {
            String token = invocation.getArgument(0);
            tokenBlacklistService.blacklistToken(token, jwtTokenProvider.getExpirationDateFromToken(token));
            return null;
        }).when(authService).logout(residentToken);

        // Trước khi logout: GET /me thành công (200)
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountId").value(3))
                .andExpect(jsonPath("$.data.personId").value(30))
                .andExpect(jsonPath("$.data.role").value("RESIDENT"));

        // Logout thành công (200)
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());

        // Sau khi logout: token cũ bị từ chối với 401
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void bqtRole_shouldAccessBqtStaffAndAllEndpoints_butForbiddenOnResidentOnly() throws Exception {
        mockMvc.perform(get("/api/v1/test-rbac/bqt-only").header("Authorization", "Bearer " + bqtToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/test-rbac/staff").header("Authorization", "Bearer " + bqtToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/test-rbac/all-roles").header("Authorization", "Bearer " + bqtToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/test-rbac/resident-only").header("Authorization", "Bearer " + bqtToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void nvRole_shouldAccessStaffAndAllEndpoints_butForbiddenOnBqtOnlyAndResidentOnly() throws Exception {
        mockMvc.perform(get("/api/v1/test-rbac/bqt-only").header("Authorization", "Bearer " + nvToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/v1/test-rbac/staff").header("Authorization", "Bearer " + nvToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/test-rbac/all-roles").header("Authorization", "Bearer " + nvToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/test-rbac/resident-only").header("Authorization", "Bearer " + nvToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void residentRole_shouldAccessResidentAndAllEndpoints_butForbiddenOnBqtAndStaff() throws Exception {
        mockMvc.perform(get("/api/v1/test-rbac/bqt-only").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/v1/test-rbac/staff").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/test-rbac/resident-only").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/test-rbac/all-roles").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/test-rbac/current-user").header("Authorization", "Bearer " + residentToken))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string("3:30:RESIDENT"));
    }
}
