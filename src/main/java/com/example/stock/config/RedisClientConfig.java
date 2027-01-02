package com.example.stock.config;

import io.lettuce.core.ClientOptions;

import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Tuần 7 – Ngày 7: khi Redis chết, lệnh gửi tới Redis phải LỖI NGAY để app đi đường dự phòng.
 *
 * Mặc định Lettuce (thư viện nói chuyện với Redis) giữ lệnh lại chờ kết nối lại, tới khi hết timeout.
 * REJECT_COMMANDS: đang mất kết nối → ném lỗi luôn (vài ms) thay vì bắt request chờ.
 */
@Configuration
public class RedisClientConfig {

    @Bean
    LettuceClientOptionsBuilderCustomizer rejectCommandsWhenDisconnected() {
        return options -> options.disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS);
    }
}
