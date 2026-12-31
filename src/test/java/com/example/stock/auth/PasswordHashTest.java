package com.example.stock.auth;

import com.example.stock.support.TestcontainersConfig;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Kiểm tra mật khẩu mẫu (băm bằng pgcrypto trong migration V7) dùng được với BCrypt của Spring. */
@SpringBootTest
@Import(TestcontainersConfig.class)   // DB riêng cho test (Testcontainers), không dùng DB dev
class PasswordHashTest {

    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    @Test
    void seededHash_matchesSamplePassword() {
        String hash = jdbc.queryForObject(
            "SELECT password_hash FROM users WHERE username = 'binh'", String.class);

        assertThat(hash).startsWith("$2a$10$");                               // dạng BCrypt, độ khó 10
        assertThat(passwordEncoder.matches("matkhau123", hash)).isTrue();      // đúng mật khẩu
        assertThat(passwordEncoder.matches("sai-mat-khau", hash)).isFalse();   // sai mật khẩu
    }

    @Test
    void samePassword_producesDifferentHashes() {
        // Có salt ngẫu nhiên → cùng mật khẩu, mỗi lần băm ra một chuỗi khác
        String h1 = passwordEncoder.encode("matkhau123");
        String h2 = passwordEncoder.encode("matkhau123");

        assertThat(h1).isNotEqualTo(h2);
        assertThat(passwordEncoder.matches("matkhau123", h1)).isTrue();
        assertThat(passwordEncoder.matches("matkhau123", h2)).isTrue();
    }
}
