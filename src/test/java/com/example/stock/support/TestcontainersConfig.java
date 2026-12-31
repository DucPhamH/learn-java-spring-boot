package com.example.stock.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostgreSQL THẬT chạy trong Docker, dựng riêng cho test.
 *
 * - Mỗi lần chạy test: Testcontainers "docker run postgres:17" ở một cổng ngẫu nhiên.
 * - @ServiceConnection: Spring tự lấy url / username / password của container để nối DB
 *   (thay cho spring.datasource.* trong application-dev.yml, không phải sửa file cấu hình nào).
 * - Flyway chạy V1 → V8 trên DB mới tinh → có sẵn bảng + dữ liệu mẫu (an, binh, admin...).
 * - Test xong, container bị xóa. DB dev (stock-postgres) không hề bị đụng tới.
 */
@TestConfiguration(proxyBeanMethods = false)
@Import(TestData.class)   // mọi test dùng TestcontainersConfig đều có sẵn TestData (cùng context → dùng chung container)
public class TestcontainersConfig {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17");   // cùng bản với compose.yaml
    }
}
