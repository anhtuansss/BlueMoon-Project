package com.bluemoon.security;

import com.bluemoon.entity.Account;
import com.bluemoon.entity.AccountRole;
import com.bluemoon.repository.AccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider tokenProvider;
    private final TokenBlacklistService tokenBlacklistService;
    /**
     * Có mặt ở ứng dụng thật. Chỉ vắng trong các bài test lát cắt @WebMvcTest (không nạp JPA);
     * khi đó bỏ qua bước tra DB và dùng vai trò trong token.
     */
    private final ObjectProvider<AccountRepository> accountRepository;

    public JwtAuthenticationFilter(JwtTokenProvider tokenProvider,
                                   TokenBlacklistService tokenBlacklistService,
                                   ObjectProvider<AccountRepository> accountRepository) {
        this.tokenProvider = tokenProvider;
        this.tokenBlacklistService = tokenBlacklistService;
        this.accountRepository = accountRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String jwt = getJwtFromRequest(request);

        if (StringUtils.hasText(jwt)
                && !tokenBlacklistService.isBlacklisted(jwt)
                && tokenProvider.validateToken(jwt)) {
            String username = tokenProvider.getUsernameFromToken(jwt);
            Long accountId = tokenProvider.getAccountIdFromToken(jwt);
            Long personId = tokenProvider.getPersonIdFromToken(jwt);
            String role = tokenProvider.getRoleFromToken(jwt);

            boolean mustChangePassword = false;
            AccountRepository repository = accountRepository.getIfAvailable();
            if (repository != null && accountId != null) {
                // Tra lại DB mỗi request: tài khoản bị khóa hoặc đổi vai trò có hiệu lực ngay, không đợi token hết hạn.
                Account account = repository.findById(accountId).orElse(null);
                if (account == null || !Boolean.TRUE.equals(account.getIsActive())) {
                    filterChain.doFilter(request, response);
                    return;
                }
                role = account.getRole().name();
                mustChangePassword = Boolean.TRUE.equals(account.getMustChangePassword());
            }

            if (mustChangePassword && !request.getRequestURI().startsWith("/api/v1/auth/")) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"error\":{\"code\":\"PASSWORD_CHANGE_REQUIRED\","
                        + "\"message\":\"Bạn cần đổi mật khẩu trước khi sử dụng hệ thống\",\"details\":[]}}");
                return;
            }

            if (isValidRole(role) && accountId != null && StringUtils.hasText(username)) {
                UserPrincipal userPrincipal = new UserPrincipal(accountId, personId, username, "", role);
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(userPrincipal, null, userPrincipal.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean isValidRole(String role) {
        if (!StringUtils.hasText(role)) {
            return false;
        }
        try {
            AccountRole.valueOf(role);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private String getJwtFromRequest(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
