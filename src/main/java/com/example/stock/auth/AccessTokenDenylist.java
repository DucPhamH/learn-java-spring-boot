package com.example.stock.auth;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Tuần 7 – Ngày 5: "bảng đen" ghi các access token đã đăng xuất.
 *
 * JWT tự chứa hạn dùng, server không lưu → bình thường không có cách nào "thu hồi" trước khi hết 15 phút.
 * Giải pháp: khi đăng xuất, ghi mã riêng của token (claim "jti") vào Redis:
 *     denylist:<jti> = 1,  TTL = thời gian còn lại của token
 * Token hết hạn thì tự nó đã vô dụng → khóa Redis cũng tự biến mất, bảng đen không bao giờ phình to.
 */
@Component
public class AccessTokenDenylist {

    private static final Logger log = LoggerFactory.getLogger(AccessTokenDenylist.class);

    private static final String PREFIX = "denylist:";

    private final StringRedisTemplate redis;

    public AccessTokenDenylist(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void revoke(Jwt jwt) {
        if (jwt.getId() == null || jwt.getExpiresAt() == null) {
            return;                                                      // token cũ (trước Ngày 5) không có jti
        }
        Duration remaining = Duration.between(Instant.now(), jwt.getExpiresAt()).plusSeconds(60);  // +60s: JwtDecoder cho lệch đồng hồ 60s
        if (!remaining.isNegative()) {
            try {
                redis.opsForValue().set(PREFIX + jwt.getId(), "1", remaining);
            } catch (DataAccessException e) {
                // Refresh token vẫn bị thu hồi trong Postgres; access token sẽ tự hết hạn sau tối đa 15 phút
                log.warn("Redis lỗi, không đưa được token {} vào bảng đen: {}", jwt.getId(), e.getMessage());
            }
        }
    }

    public boolean isRevoked(String jti) {
        if (jti == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(redis.hasKey(PREFIX + jti));
        } catch (DataAccessException e) {
            // Ngày 7 – LỰA CHỌN: Redis chết → coi như CHƯA thu hồi (fail-open).
            // Nếu chặn (fail-closed) thì MỌI request có token đều 401 → cả app dừng chỉ vì Redis.
            // Cái giá: token đã đăng xuất dùng lại được trong lúc Redis chết (vẫn hết hạn sau tối đa 15 phút).
            log.warn("Redis lỗi, bỏ qua kiểm tra bảng đen cho token {}: {}", jti, e.getMessage());
            return false;
        }
    }
}
