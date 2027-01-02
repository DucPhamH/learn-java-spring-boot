package com.example.stock.config;

import com.example.stock.auth.AccessTokenDenylist;
import com.example.stock.auth.NotRevokedValidator;

import java.nio.charset.StandardCharsets;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

/**
 * Cấu hình ký JWT bằng HS256 (HMAC-SHA256) với một secret dùng chung.
 * Ai có secret thì vừa KÝ được token, vừa KIỂM TRA được token → secret phải giữ bí mật tuyệt đối.
 */
@Configuration
public class JwtConfig {

    private final SecretKey secretKey;

    public JwtConfig(@Value("${app.jwt.secret}") String secret) {
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.jwt.secret phải có ít nhất 32 byte cho HS256");
        }
        this.secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    /** Dùng để KÝ token khi đăng nhập (Ngày 3). */
    @Bean
    JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey));
    }

    /**
     * Dùng để KIỂM TRA token ở mọi request (Ngày 4):
     *  - chữ ký có đúng secret không (token bị sửa → sai chữ ký → từ chối)
     *  - còn hạn không ("exp"; mặc định cho lệch đồng hồ tối đa 60 giây)
     *  - (Tuần 7, Ngày 5) chưa bị thu hồi: jti không nằm trong bảng đen Redis
     */
    @Bean
    JwtDecoder jwtDecoder(AccessTokenDenylist denylist) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefault(),          // kiểm tra hạn dùng như trước
            new NotRevokedValidator(denylist)));    // + kiểm tra bảng đen
        return decoder;
    }

    /**
     * Đọc claim "roles": ["USER"] trong token thành quyền "ROLE_USER" mà Spring Security hiểu.
     * (Spring quy ước vai trò có tiền tố ROLE_, để hasRole("ADMIN") tìm "ROLE_ADMIN".)
     */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }
}
