package com.example.stock.auth;

import com.example.stock.auth.dto.LoginRequest;
import com.example.stock.auth.dto.LoginResponse;
import com.example.stock.auth.dto.RegisterRequest;
import com.example.stock.user.dto.UserResponse;

import java.time.Duration;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")       // SecurityConfig: /api/auth/** permitAll → không cần đăng nhập
public class AuthController {

    static final String REFRESH_COOKIE = "refresh_token";

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;
    private final boolean secureCookie;

    public AuthController(AuthService authService, RefreshTokenService refreshTokenService,
                          @Value("${app.cookie.secure}") boolean secureCookie) {
        this.authService = authService;
        this.refreshTokenService = refreshTokenService;
        this.secureCookie = secureCookie;
    }

    // POST /api/auth/login  {"username":"binh","password":"matkhau123"}
    // → body:   {"accessToken":"eyJ...","tokenType":"Bearer","expiresIn":900}
    // → cookie: refresh_token=...; HttpOnly; SameSite=Strict; Path=/api/auth
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        return withTokens(authService.login(req));
    }

    // POST /api/auth/refresh   (trình duyệt TỰ gửi cookie refresh_token, không cần body)
    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(
            @CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        if (refreshToken == null) {
            throw new BadCredentialsException("Chưa đăng nhập");                     // → 401
        }
        return withTokens(refreshTokenService.rotate(refreshToken));
    }

    // POST /api/auth/logout → thu hồi refresh token + xóa cookie
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        if (refreshToken != null) {
            refreshTokenService.revoke(refreshToken);
        }
        return ResponseEntity.noContent()
            .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())   // Max-Age=0 → xóa cookie
            .build();
    }

    // POST /api/auth/register  {"username":"chi","password":"matkhau123"}
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    /** Access token → body JSON; refresh token → cookie HttpOnly. */
    private ResponseEntity<LoginResponse> withTokens(IssuedTokens tokens) {
        ResponseCookie cookie = refreshCookie(tokens.refreshToken(), Duration.ofSeconds(tokens.refreshExpiresIn()));
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookie.toString())
            .body(new LoginResponse(tokens.accessToken(), "Bearer", tokens.accessExpiresIn()));
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
            .httpOnly(true)            // JavaScript KHÔNG đọc được → mã độc (XSS) không lấy được token
            .secure(secureCookie)      // chỉ gửi qua HTTPS (bật trên production; localhost dùng HTTP nên tắt)
            .sameSite("Strict")        // trang web lạ không khiến trình duyệt gửi kèm cookie này (chống CSRF)
            .path("/api/auth")         // chỉ gửi kèm khi gọi /api/auth/..., không gửi theo mọi request API
            .maxAge(maxAge)
            .build();
    }
}
