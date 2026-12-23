package com.carwash.config;

import com.carwash.security.JwtAccessDeniedHandler;
import com.carwash.security.JwtAuthenticationEntryPoint;
import com.carwash.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final JwtAccessDeniedHandler jwtAccessDeniedHandler;

    /** 允許跨來源呼叫的前端網域（逗號分隔），由 app.cors.allowed-origins / CORS_ALLOWED_ORIGINS 設定 */
    @Value("${app.cors.allowed-origins}")
    private List<String> allowedOrigins;

    /** 不需要登入即可存取的公開端點 */
    private static final String[] PUBLIC_ENDPOINTS = {
            "/api/branches",                   // 會員註冊、登入、預約前先選分店
            "/api/members/register",
            "/api/members/login",
            "/api/members/forgot-username",
            "/api/members/recover-username",
            "/api/members/forgot-password",
            "/api/members/reset-password",
            "/api/members/line/authorize-url",
            "/api/members/line/login",
            "/api/members/line/liff-config",
            "/api/members/line/liff-login",
            "/api/members/google/authorize-url",
            "/api/members/google/login",
            "/api/line/webhook",               // LINE 機器人 Webhook，無 JWT，靠 X-Line-Signature 驗證
            "/api/admin/login",
            "/api/admin/totp/verify",          // TOTP 登入第二步，身分靠 challengeToken（controller 內驗證）
            "/api/payments/newebpay/notify",   // 藍新 NotifyURL，無 JWT，靠 TradeSha 驗證
            "/api/payments/newebpay/return",   // 藍新 ReturnURL，使用者瀏覽器導回
            "/api/payments/linepay/confirm",   // LINE Pay confirmUrl，使用者瀏覽器導回，靠 orderId + transactionId 比對
            "/api/payments/linepay/cancel",    // LINE Pay cancelUrl，使用者在付款頁按取消
            "/actuator/health",                // 部署後健康檢查；Nginx 只轉發 /api/，外部連不到
            "/actuator/health/**",
            "/swagger-ui/**",
            "/v3/api-docs/**"
    };

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(jwtAccessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        // SSE 推播連線結束時 Tomcat 會做一次非同步分派（沒有 JWT），
                        // 原本的請求已在第一次分派驗過權限，這裡放行，否則會在已送出的回應上報錯
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        // 後台服務清單含已下架項目，必須放在下面公開的 GET /api/services/** 之前
                        .requestMatchers(HttpMethod.GET, "/api/services/admin/**").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        // 服務項目清單開放未登入瀏覽（洗車服務瀏覽功能）
                        .requestMatchers(HttpMethod.GET, "/api/services/**").permitAll()
                        // 首頁天氣要顯示哪個縣市，未登入的訪客也要能讀
                        .requestMatchers(HttpMethod.GET, "/api/settings/weather").permitAll()
                        // 公開評價（帳號半隱藏），未登入也能看
                        .requestMatchers(HttpMethod.GET, "/api/reviews/public", "/api/reviews/public/summary").permitAll()
                        // 手動標記付款成功/失敗只有後台能用，避免會員自己把付款單改成已付款
                        .requestMatchers("/api/payments/callback/**").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        .requestMatchers(HttpMethod.POST, "/api/payments/reservations/*/cash/collect").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        // 後台管理相關端點僅限 ADMIN / STAFF
                        // 營收報表涉及財務數字，只開放給 ADMIN，STAFF 不行（必須放在 /api/admin/** 之前）
                        .requestMatchers("/api/admin/reports/**").hasAnyRole("ADMIN", "MANAGER")
                        // 後台帳號修改自己的密碼：包含只能看班表的 EMPLOYEE（必須放在 /api/admin/** 之前）
                        .requestMatchers(HttpMethod.POST, "/api/admin/password").hasAnyRole("ADMIN", "MANAGER", "STAFF", "EMPLOYEE")
                        // 重置別人的兩步驟驗證只有總部 ADMIN（店長不行），必須放在 /api/admin/accounts/** 之前
                        .requestMatchers(HttpMethod.POST, "/api/admin/accounts/*/totp/reset").hasRole("ADMIN")
                        // 帳號管理（建立後台帳號）只有 ADMIN
                        .requestMatchers("/api/admin/accounts/**").hasAnyRole("ADMIN", "MANAGER")
                        // 分店的新增／修改只有總部 ADMIN（公開的分店列表是 GET /api/branches，放在下面）
                        .requestMatchers("/api/admin/branches/**").hasRole("ADMIN")
                        // EMPLOYEE（一般員工）只開放查看總班表，其他後台端點一律不行
                        .requestMatchers(HttpMethod.GET, "/api/admin/schedules", "/api/closed-dates").hasAnyRole("ADMIN", "MANAGER", "STAFF", "EMPLOYEE", "MEMBER")
                        // 操作台 PIN 碼只有 ADMIN 能設定，否則平板登入的 STAFF 帳號可以改掉別人的 PIN（必須放在 /api/employees/** 之前）
                        .requestMatchers(HttpMethod.PUT, "/api/employees/*/pin").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers("/api/admin/**", "/api/employees/**").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        // 現場操作台（現場訂單與收款）僅限後台；否則會被下面的 anyRequest() 放行給 MEMBER
                        .requestMatchers("/api/staff/**").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        // 預約的確認／完成是後台作業；跨會員的日期區間查詢會洩漏所有人的預約
                        .requestMatchers(HttpMethod.PUT, "/api/reservations/*/confirm", "/api/reservations/*/complete", "/api/reservations/*/assign").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        .requestMatchers(HttpMethod.GET, "/api/reservations/by-date-range", "/api/reservations/*/assignable-employees").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        // 建立優惠券與發放只有後台能做，否則會員可以自己印券、發券給自己
                        .requestMatchers(HttpMethod.POST, "/api/coupons", "/api/coupons/*/issue", "/api/coupons/*/issue-batch").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        .requestMatchers(HttpMethod.POST, "/api/services/**").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        .requestMatchers(HttpMethod.PUT, "/api/services/**").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        .requestMatchers(HttpMethod.DELETE, "/api/services/**").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        // 服務項目封面圖只有後台可以上傳；評價附圖/會員大頭照登入即可，走下面的 anyRequest()
                        .requestMatchers(HttpMethod.POST, "/api/files/service-images").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        // 刪檔只限後台：沒有記錄上傳者，無法判斷檔案是不是會員自己的，所以會員一律不能刪
                        .requestMatchers(HttpMethod.DELETE, "/api/files").hasAnyRole("ADMIN", "MANAGER", "STAFF")
                        .requestMatchers("/api/coupons/**").hasAnyRole("ADMIN", "MANAGER", "STAFF", "MEMBER")
                        // 其餘會員相關端點（預約、付款、評價、車輛）；明確排除 EMPLOYEE，
                        // 否則一般員工的 id 會被會員端 API 當成 memberId 使用
                        .anyRequest().hasAnyRole("ADMIN", "MANAGER", "STAFF", "MEMBER"))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
