package com.example.stock.auth;

import com.example.stock.auth.dto.LoginRequest;
import com.example.stock.auth.dto.LoginResponse;
import com.example.stock.auth.dto.RegisterRequest;
import com.example.stock.user.dto.UserResponse;

import java.time.Duration;

import jakarta.validation.Valid;

import com.example.stock.ratelimit.RateLimiter;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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
    private final RateLimiter rateLimiter;
    private final AccessTokenDenylist accessTokenDenylist;
    private final int maxLoginFailures;
    private final Duration loginWindow;

    public AuthController(AuthService authService, RefreshTokenService refreshTokenService,
                          @Value("${app.cookie.secure}") boolean secureCookie,
                          RateLimiter rateLimiter,
                          AccessTokenDenylist accessTokenDenylist,
                          @Value("${app.rate-limit.login-failures:5}") int maxLoginFailures,
                          @Value("${app.rate-limit.login-window:1m}") Duration loginWindow) {
        this.authService = authService;
        this.refreshTokenService = refreshTokenService;
        this.secureCookie = secureCookie;
        this.rateLimiter = rateLimiter;
        this.accessTokenDenylist = accessTokenDenylist;
        this.maxLoginFailures = maxLoginFailures;
        this.loginWindow = loginWindow;
    }

    // POST /api/auth/login  {"username":"binh","password":"matkhau123"}
    // → body:   {"accessToken":"eyJ...","tokenType":"Bearer","expiresIn":900}
    // → cookie: refresh_token=...; HttpOnly; SameSite=Strict; Path=/api/auth
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        // Tuần 7 – Ngày 4: chống dò mật khẩu. Mỗi IP chỉ được sai 5 lần / phút; đủ 5 lần thì chặn (429) tới hết phút.
        // (Chạy sau nginx/load balancer thì IP thật nằm ở header X-Forwarded-For — cần cấu hình thêm.)
        String key = "rate:login-fail:" + http.getRemoteAddr();
        rateLimiter.rejectIfReached(key, maxLoginFailures);          // đã sai đủ 5 lần → 429, không kiểm tra mật khẩu nữa
        try {
            return withTokens(authService.login(req));
        } catch (BadCredentialsException e) {
            rateLimiter.hit(key, loginWindow);                       // chỉ lần SAI mới bị đếm
            throw e;                                                 // vẫn trả 401 như cũ
        }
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
    //                        + (Tuần 7, Ngày 5) đưa access token đang dùng vào bảng đen Redis → hết dùng được NGAY
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken,
                                       @AuthenticationPrincipal Jwt jwt) {
        if (refreshToken != null) {
            refreshTokenService.revoke(refreshToken);
        }
        if (jwt != null) {                      // có gửi kèm "Authorization: Bearer ..." hợp lệ
            accessTokenDenylist.revoke(jwt);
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
