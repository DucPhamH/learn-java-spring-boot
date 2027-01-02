package com.example.stock.auth;

import com.example.stock.user.User;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Tạo (ký) access token JWT cho một user. */
@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final Duration accessTokenTtl;

    public JwtService(JwtEncoder jwtEncoder, @Value("${app.jwt.access-token-ttl}") Duration accessTokenTtl) {
        this.jwtEncoder = jwtEncoder;
        this.accessTokenTtl = accessTokenTtl;
    }

    public String createAccessToken(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .id(UUID.randomUUID().toString())                   // mã riêng của token ("jti") — để thu hồi khi đăng xuất (Tuần 7, Ngày 5)
            .issuer("stock-app")                                // ai cấp token
            .subject(user.getUsername())                        // token này của ai ("sub")
            .issuedAt(now)                                      // cấp lúc nào ("iat")
            .expiresAt(now.plus(accessTokenTtl))                // hết hạn lúc nào ("exp")
            .claim("roles", List.of(user.getRole().name()))     // vai trò, dùng để phân quyền (Ngày 5)
            .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public Duration accessTokenTtl() {
        return accessTokenTtl;
    }
}
