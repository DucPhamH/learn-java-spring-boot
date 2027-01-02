package com.example.stock.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Tuần 7 – Ngày 7: chỉ có Postgres, KHÔNG có Redis → để thử app chạy thế nào khi Redis chết. */
@TestConfiguration(proxyBeanMethods = false)
@Import(TestData.class)
public class PostgresOnlyTestConfig {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17");
    }
}
