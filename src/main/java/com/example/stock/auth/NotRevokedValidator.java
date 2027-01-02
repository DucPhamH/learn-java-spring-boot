package com.example.stock.auth;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Tuần 7 – Ngày 5: thêm một bước kiểm tra vào JwtDecoder (sau kiểm tra chữ ký + hạn dùng):
 * jti có trong bảng đen Redis → từ chối → 401.
 * REST và WebSocket (WebSocketAuthInterceptor) dùng CHUNG JwtDecoder → cả hai đều được bảo vệ.
 */
public class NotRevokedValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error REVOKED =
        new OAuth2Error("invalid_token", "Token đã bị thu hồi (đã đăng xuất)", null);

    private final AccessTokenDenylist denylist;

    public NotRevokedValidator(AccessTokenDenylist denylist) {
        this.denylist = denylist;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        return denylist.isRevoked(jwt.getId())
            ? OAuth2TokenValidatorResult.failure(REVOKED)
            : OAuth2TokenValidatorResult.success();
    }
}
