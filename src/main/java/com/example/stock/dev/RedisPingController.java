package com.example.stock.dev;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tuần 7 – Ngày 1: thử đọc/ghi Redis từ Spring. CHỈ chạy ở profile dev (@Profile), production không có API này.
 *
 * StringRedisTemplate giống một Map<String, String>, nhưng Map đó nằm trong Redis (máy khác),
 * nên mọi backend đều thấy chung một dữ liệu.
 */
@Profile("dev")
@RestController
public class RedisPingController {

    private final StringRedisTemplate redis;   // Spring Boot tự tạo bean này khi có spring-boot-starter-data-redis

    public RedisPingController(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @GetMapping("/api/dev/redis-ping")
    public Map<String, Object> ping() {
        String key = "dev:ping";

        // SET dev:ping "<giờ hiện tại>" EX 30   → ghi, tự xóa sau 30 giây
        redis.opsForValue().set(key, Instant.now().toString(), Duration.ofSeconds(30));

        // GET dev:ping                          → đọc lại
        String value = redis.opsForValue().get(key);

        // INCR dev:ping-count                   → cộng 1 (an toàn khi nhiều request cùng lúc)
        Long count = redis.opsForValue().increment("dev:ping-count");

        // TTL dev:ping                          → còn bao nhiêu giây thì tự xóa
        Long ttl = redis.getExpire(key);

        return Map.of("key", key, "value", value, "ttlSeconds", ttl, "pingCount", count);
    }
}
