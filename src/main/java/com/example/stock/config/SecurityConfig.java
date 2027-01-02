package com.example.stock.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Cấu hình Spring Security: request nào được vào tự do, request nào phải đăng nhập.
 * Mọi request đi qua chuỗi filter này TRƯỚC khi tới controller.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity   // bật @PreAuthorize trên từng hàm (Ngày 5)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            SecurityProblemHandler problemHandler) throws Exception {
        http
            // Dùng cấu hình CORS đã có trong CorsConfig (cho Next.js ở localhost:3000)
            .cors(Customizer.withDefaults())

            // API dùng token trong header Authorization, không dùng cookie session
            // → tấn công CSRF không áp dụng, tắt đi
            .csrf(csrf -> csrf.disable())

            // Server không giữ session: mỗi request tự mang token chứng minh mình là ai
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            // Quy tắc truy cập: đọc TỪ TRÊN XUỐNG, quy tắc đầu tiên khớp sẽ thắng
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/stocks/**").permitAll()   // ai cũng xem giá được
                .requestMatchers("/api/stocks/**").hasRole("ADMIN")             // tạo / sửa / xóa mã: chỉ ADMIN (Ngày 5)
                .requestMatchers("/api/auth/**").permitAll()                    // đăng ký, đăng nhập (Ngày 2–3)
                .requestMatchers("/hello", "/time").permitAll()                 // bài tuần 1
                // Mở kết nối WebSocket (Tuần 6). Không kiểm tra token ở đây vì trình duyệt không gửi được
                // header Authorization lúc mở WebSocket → WebSocketAuthInterceptor kiểm tra ở bước STOMP CONNECT.
                .requestMatchers("/ws/**").permitAll()
                .anyRequest().authenticated())                                   // còn lại: phải đăng nhập

            // Đọc JWT trong header "Authorization: Bearer <token>" ở MỌI request.
            // Thêm filter BearerTokenAuthenticationFilter vào chuỗi; dùng bean JwtDecoder +
            // JwtAuthenticationConverter trong JwtConfig. Token hỏng/hết hạn → problemHandler (401).
            .oauth2ResourceServer(o -> o
                .jwt(Customizer.withDefaults())
                .authenticationEntryPoint(problemHandler))

            // 403 (đã đăng nhập nhưng thiếu quyền) → problemHandler trả JSON.
            // Dòng authenticationEntryPoint ở đây thật ra trùng với dòng trong oauth2ResourceServer
            // (Spring đã tự dùng problemHandler cho 401 khi không có token — đã thử: bỏ đi vẫn chạy y hệt).
            // Giữ lại cho dễ đọc, và để 401 vẫn trả JSON nếu sau này bỏ JWT.
            .exceptionHandling(e -> e
                .authenticationEntryPoint(problemHandler)
                .accessDeniedHandler(problemHandler));

        return http.build();
    }

    /**
     * Băm và kiểm tra mật khẩu bằng BCrypt.
     *   encode("matkhau123")            → "$2a$10$N9qo8uLO..." (mỗi lần ra chuỗi khác vì có salt ngẫu nhiên)
     *   matches("matkhau123", "$2a$...") → true
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
