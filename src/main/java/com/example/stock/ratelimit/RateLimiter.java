package com.example.stock.ratelimit;

import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Tuần 7 – Ngày 4: "cuốn sổ đếm của bảo vệ" nằm trong Redis.
 *
 * Mỗi khóa (ví dụ  rate:orders:an ) là một bộ đếm. Lần đầu đếm thì đặt hạn sống = window;
 * hết hạn → Redis tự xóa khóa → đếm lại từ 0. Kiểu này gọi là "fixed window" (cửa sổ cố định).
 *
 * Vì sao Redis mà không phải HashMap trong Java: chạy 2 backend thì mỗi máy có một HashMap riêng,
 * kẻ spam được gấp đôi số lần. Redis là cuốn sổ CHUNG cho mọi máy.
 */
@Component
public class RateLimiter {

    /**
     * INCR và PEXPIRE gửi CHUNG trong một đoạn Lua → Redis chạy liền một mạch, không lệnh nào chen vào giữa.
     * Nếu gửi 2 lệnh riêng mà app chết ngay sau INCR, khóa sẽ không bao giờ hết hạn → người đó bị chặn mãi.
     */
    private static final RedisScript<Long> INCR_WITH_TTL = new DefaultRedisScript<>("""
        local count = redis.call('INCR', KEYS[1])
        if count == 1 then
            redis.call('PEXPIRE', KEYS[1], ARGV[1])
        end
        return count
        """, Long.class);

    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Đếm thêm 1 lượt; vượt quá limit trong window → ném TooManyRequestsException (→ HTTP 429). */
    public void acquire(String key, int limit, Duration window) {
        long count = hit(key, window);
        if (count > limit) {
            throw new TooManyRequestsException(retryAfterSeconds(key));
        }
    }

    /** Chỉ KIỂM TRA (không đếm): đã dùng hết lượt chưa? Dùng cho đăng nhập: kiểm tra trước, sai mới đếm. */
    public void rejectIfReached(String key, int limit) {
        String value = redis.opsForValue().get(key);
        if (value != null && Long.parseLong(value) >= limit) {
            throw new TooManyRequestsException(retryAfterSeconds(key));
        }
    }

    /** Đếm thêm 1 lượt, trả về số lượt đã dùng trong cửa sổ hiện tại. */
    public long hit(String key, Duration window) {
        return redis.execute(INCR_WITH_TTL, List.of(key), String.valueOf(window.toMillis()));
    }

    private long retryAfterSeconds(String key) {
        Long ttl = redis.getExpire(key);             // còn bao nhiêu giây thì khóa tự xóa
        return ttl == null || ttl < 1 ? 1 : ttl;
    }
}
