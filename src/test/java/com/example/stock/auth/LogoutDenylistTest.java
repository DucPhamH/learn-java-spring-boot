package com.example.stock.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

/** Tuần 7 – Ngày 5: đăng xuất → access token vào bảng đen Redis → dùng lại bị 401 ngay. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class LogoutDenylistTest {

    @Autowired MockMvc mvc;
    @Autowired JwtService jwtService;
    @Autowired JwtDecoder jwtDecoder;
    @Autowired StringRedisTemplate redis;
    @Autowired TestData testData;

    @Test
    void afterLogout_sameTokenIsRejected_otherTokensStillWork() throws Exception {
        User u = testData.newUser(0);
        String token = jwtService.createAccessToken(u);          // ví dụ: máy tính
        String otherToken = jwtService.createAccessToken(u);     // ví dụ: điện thoại (đăng nhập riêng)

        assertThat(status(get("/api/me"), token)).isEqualTo(200);

        assertThat(status(post("/api/auth/logout"), token)).isEqualTo(204);

        assertThat(status(get("/api/me"), token)).as("token đã đăng xuất").isEqualTo(401);
        assertThat(status(get("/api/me"), otherToken)).as("token khác của cùng người").isEqualTo(200);
    }

    @Test
    void denylistKeyLivesOnlyAsLongAsTheToken() throws Exception {
        String token = jwtService.createAccessToken(testData.newUser(0));
        String jti = jwtDecoder.decode(token).getId();
        assertThat(jti).isNotBlank();

        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token));

        assertThat(redis.opsForValue().get("denylist:" + jti)).isEqualTo("1");
        long ttl = redis.getExpire("denylist:" + jti);
        assertThat(ttl).isBetween(900L, 960L);                   // 15 phút còn lại + 60 giây lệch đồng hồ
    }

    private int status(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, String token)
            throws Exception {
        return mvc.perform(req.header("Authorization", "Bearer " + token)).andReturn().getResponse().getStatus();
    }
}
