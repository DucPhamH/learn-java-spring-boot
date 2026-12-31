package com.example.stock.auth;

import com.example.stock.auth.dto.LoginRequest;
import com.example.stock.auth.dto.LoginResponse;
import com.example.stock.auth.dto.RefreshRequest;
import com.example.stock.auth.dto.RegisterRequest;
import com.example.stock.user.dto.UserResponse;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")       // SecurityConfig: /api/auth/** permitAll → không cần đăng nhập
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;

    public AuthController(AuthService authService, RefreshTokenService refreshTokenService) {
        this.authService = authService;
        this.refreshTokenService = refreshTokenService;
    }

    // POST /api/auth/login  {"username":"binh","password":"matkhau123"}
    // → {"accessToken":"eyJ...","tokenType":"Bearer","expiresIn":900}
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }

    // POST /api/auth/refresh  {"refreshToken":"..."} → cặp token MỚI, token cũ bị thu hồi
    @PostMapping("/refresh")
    public LoginResponse refresh(@Valid @RequestBody RefreshRequest req) {
        return refreshTokenService.rotate(req.refreshToken());
    }

    // POST /api/auth/logout  {"refreshToken":"..."} → thu hồi refresh token, không gia hạn được nữa
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest req) {
        refreshTokenService.revoke(req.refreshToken());
    }

    // POST /api/auth/register  {"username":"chi","password":"matkhau123"}
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }
}
