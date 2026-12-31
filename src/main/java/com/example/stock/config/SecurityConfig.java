package com.example.stock.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

/**
 * Cấu hình Spring Security: request nào được vào tự do, request nào phải đăng nhập.
 * Mọi request đi qua chuỗi filter này TRƯỚC khi tới controller.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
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
                .requestMatchers("/api/auth/**").permitAll()                    // đăng ký, đăng nhập (Ngày 2–3)
                .requestMatchers("/hello", "/time").permitAll()                 // bài tuần 1
                .anyRequest().authenticated())                                   // còn lại: phải đăng nhập

            // Chưa đăng nhập → trả 401 (Ngày 4 sẽ đổi sang JSON ProblemDetail)
            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));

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
