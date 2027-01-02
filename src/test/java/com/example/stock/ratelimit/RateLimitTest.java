package com.example.stock.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Tuần 7 – Ngày 4: giới hạn tốc độ bằng bộ đếm trong Redis → 429 Too Many Requests. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class RateLimitTest {

    @Autowired MockMvc mvc;
    @Autowired TestData testData;

    @Test
    void wrongPassword_5timesThen429_evenWithCorrectPassword() throws Exception {
        User u = testData.newUser(0);
        String ip = randomIp();                      // mỗi test một IP riêng → không ảnh hưởng test khác

        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            statuses.add(login(ip, u.getUsername(), "sai-mat-khau").getResponse().getStatus());
        }
        assertThat(statuses).containsExactly(401, 401, 401, 401, 401, 429, 429);

        // Đã bị chặn: nhập ĐÚNG mật khẩu cũng 429 → kẻ dò mật khẩu không biết mình đoán trúng
        MvcResult blocked = login(ip, u.getUsername(), TestData.PASSWORD);
        assertThat(blocked.getResponse().getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(blocked.getResponse().getHeader("Retry-After"))).isBetween(1L, 60L);

        // IP khác không bị ảnh hưởng
        assertThat(login(randomIp(), u.getUsername(), TestData.PASSWORD).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void successfulLogins_areNotCounted() throws Exception {
        User u = testData.newUser(0);
        String ip = randomIp();
        for (int i = 0; i < 8; i++) {
            assertThat(login(ip, u.getUsername(), TestData.PASSWORD).getResponse().getStatus()).isEqualTo(200);
        }
    }

    @Test
    void moreThan10OrdersPerSecond_get429() throws Exception {
        String username = testData.newUser(0).getUsername();

        // Mã không tồn tại → mỗi request trả 404 rất nhanh (qua bộ đếm trước rồi mới tìm mã).
        // 12 request liên tiếp trong chưa tới 1 giây: 10 lượt đầu được qua, 2 lượt sau bị chặn.
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            statuses.add(mvc.perform(post("/api/me/orders")
                    .with(jwt().jwt(j -> j.subject(username)))
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"symbol\":\"KHONGCO\",\"side\":\"BUY\",\"quantity\":1,\"price\":1000}"))
                .andReturn().getResponse().getStatus());
        }
        assertThat(statuses.subList(0, 10)).containsOnly(404);
        assertThat(statuses.subList(10, 12)).containsOnly(429);
    }

    private MvcResult login(String ip, String username, String password) throws Exception {
        return mvc.perform(post("/api/auth/login")
                .with(request -> { request.setRemoteAddr(ip); return request; })
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
            .andReturn();
    }

    private static String randomIp() {
        var r = ThreadLocalRandom.current();
        return "10." + r.nextInt(256) + "." + r.nextInt(256) + "." + r.nextInt(1, 255);
    }
}
