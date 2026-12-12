package com.carwash.security;

import com.carwash.config.TotpProperties;
import com.carwash.constant.SecurityConstants;
import com.carwash.response.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;
    private final CustomUserDetailsService userDetailsService;
    private final TotpProperties totpProperties;
    private final ObjectMapper objectMapper;

    /** 強制 2FA 但帳號尚未啟用時，只放行設定相關端點 */
    private static final Set<String> TOTP_SETUP_PATHS = Set.of(
            "/api/admin/totp/status", "/api/admin/totp/setup", "/api/admin/totp/enable");

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                     @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {

        String token = resolveToken(request);

        // 只有正式 token 能建立登入狀態；TOTP 第二步前的暫時 token（totp_pending）不能用在任何 API
        if (token != null && jwtTokenProvider.isValid(token) && jwtTokenProvider.isFullToken(token)
                && SecurityContextHolder.getContext().getAuthentication() == null) {

            try {
                UserDetails userDetails = userDetailsService.loadByIdAndRole(
                        jwtTokenProvider.getUserId(token), jwtTokenProvider.getRole(token));

                // token 還沒過期，但帳號可能已被停用或刪除：此時不建立認證，讓後面回 401
                if (userDetails.isEnabled()) {
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                    if (setupRequired((UserPrincipal) userDetails) && !TOTP_SETUP_PATHS.contains(request.getRequestURI())) {
                        rejectSetupRequired(response);
                        return;
                    }
                }
            } catch (UsernameNotFoundException e) {
                // 帳號已不存在，視為未登入
            }
        }

        filterChain.doFilter(request, response);
    }

    private boolean setupRequired(UserPrincipal principal) {
        return totpProperties.isRequiredForAdmin()
                && SecurityConstants.ROLE_ADMIN.equals(principal.getRole())
                && !principal.isTotpEnabled();
    }

    private void rejectSetupRequired(HttpServletResponse response) throws IOException {
        SecurityContextHolder.clearContext();
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(
                ApiResponse.error(HttpStatus.FORBIDDEN.value(), "請先完成兩步驟驗證設定")));
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader(SecurityConstants.AUTH_HEADER);
        if (header != null && header.startsWith(SecurityConstants.TOKEN_PREFIX)) {
            return header.substring(SecurityConstants.TOKEN_PREFIX.length());
        }
        return null;
    }
}
