package com.example.stock.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.BadCredentialsException;

/**
 * Integration test với DB THẬT cho refresh token.
 * KHÔNG có @Transactional: mỗi lần gọi service là một transaction thật, có COMMIT/ROLLBACK thật
 * → bắt được lỗi thiếu noRollbackFor, điều mà test Mockito (RefreshTokenServiceTest) KHÔNG làm được.
 */
@SpringBootTest
@Import(TestcontainersConfig.class)   // DB riêng cho test (Testcontainers), không dùng DB dev
class RefreshTokenIntegrationTest {

    @Autowired RefreshTokenService refreshTokenService;
    @Autowired TestData testData;

    @Test
    void reusedRefreshToken_revokesAllTokensInDatabase() {
        User u = testData.newUser(0);
        String rt1 = refreshTokenService.issueTokens(u).refreshToken();
        String rt2 = refreshTokenService.rotate(rt1).refreshToken();     // chủ thật xoay vòng: rt1 → rt2

        assertThatThrownBy(() -> refreshTokenService.rotate(rt1))        // kẻ trộm dùng lại rt1
            .isInstanceOf(BadCredentialsException.class);

        // rt2 cũng phải bị thu hồi THẬT trong DB (không bị rollback theo exception ở trên)
        assertThatThrownBy(() -> refreshTokenService.rotate(rt2))
            .as("thiếu noRollbackFor thì việc thu hồi bị rollback → rt2 vẫn dùng được")
            .isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void logout_thenRefresh_fails() {
        User u = testData.newUser(0);
        String rt = refreshTokenService.issueTokens(u).refreshToken();

        refreshTokenService.revoke(rt);

        assertThatThrownBy(() -> refreshTokenService.rotate(rt)).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void rotate_returnsNewWorkingToken() {
        User u = testData.newUser(0);
        String rt1 = refreshTokenService.issueTokens(u).refreshToken();

        String rt2 = refreshTokenService.rotate(rt1).refreshToken();

        assertThat(rt2).isNotEqualTo(rt1);
        assertThat(refreshTokenService.rotate(rt2).refreshToken()).isNotBlank();   // rt2 dùng được
    }
}
