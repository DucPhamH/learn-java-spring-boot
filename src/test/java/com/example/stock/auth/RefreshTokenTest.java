package com.example.stock.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.stock.user.Role;
import com.example.stock.user.User;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class RefreshTokenTest {

    private static final User BINH = new User("binh", 0, "hash", Role.USER);

    @Test
    void newToken_isNotRevokedNorExpired() {
        RefreshToken t = new RefreshToken(BINH, "hash", Instant.now().plus(Duration.ofDays(7)));

        assertThat(t.isRevoked()).isFalse();
        assertThat(t.isExpired()).isFalse();
    }

    @Test
    void tokenPastExpiry_isExpired() {
        RefreshToken t = new RefreshToken(BINH, "hash", Instant.now().minusSeconds(1));

        assertThat(t.isExpired()).isTrue();
    }

    @Test
    void revokeTwice_keepsFirstRevokeTime() throws Exception {
        RefreshToken t = new RefreshToken(BINH, "hash", Instant.now().plus(Duration.ofDays(7)));

        t.revoke();
        Instant first = t.getRevokedAt();
        Thread.sleep(5);
        t.revoke();                                     // thu hồi lần 2 (đăng xuất 2 lần)

        assertThat(t.isRevoked()).isTrue();
        assertThat(t.getRevokedAt()).isEqualTo(first);  // không ghi đè thời điểm thu hồi ban đầu
    }
}
