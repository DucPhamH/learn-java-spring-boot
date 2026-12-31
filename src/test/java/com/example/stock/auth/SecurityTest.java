package com.example.stock.auth;

import com.example.stock.support.TestcontainersConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test BẢO MẬT tự động: đi qua đúng filter chain thật của Spring Security.
 *
 * MockMvc giả lập request HTTP mà không cần bật server thật.
 * jwt() giả lập "đã có token hợp lệ của ai, vai trò gì" → không cần đăng nhập thật cho mỗi test.
 *
 * ⚠️ Chạy trên DB dev (Docker phải bật). Tuần 6 chuyển sang Testcontainers.
 */
@SpringBootTest
@Import(TestcontainersConfig.class)   // DB riêng cho test (Testcontainers), không dùng DB dev
@AutoConfigureMockMvc
class SecurityTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    // ─── 401: chưa đăng nhập / token hỏng ───

    @Test
    void noToken_returns401Json() throws Exception {
        mvc.perform(get("/api/me"))
           .andExpect(status().isUnauthorized())
           .andExpect(header().string("WWW-Authenticate", "Bearer"))
           .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void forgedToken_returns401() throws Exception {
        // Token "trông như" JWT nhưng chữ ký không do server ký → JwtDecoder thật từ chối
        String forged = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJhZG1pbiIsInJvbGVzIjpbIkFETUlOIl19.chu-ky-gia";
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + forged))
           .andExpect(status().isUnauthorized());
    }

    @Test
    void publicEndpoint_worksWithoutToken() throws Exception {
        mvc.perform(get("/api/stocks/FPT")).andExpect(status().isOk());
    }

    // ─── 403: đã đăng nhập nhưng thiếu quyền ───

    @Test
    void user_cannotCreateStock_403() throws Exception {
        mvc.perform(post("/api/stocks").with(asUser("binh"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"symbol\":\"XXX\",\"price\":1000}"))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void admin_passesStockWriteRule() throws Exception {
        // Mã không tồn tại → 404: chứng tỏ admin ĐÃ QUA được lớp phân quyền và vào tới service
        mvc.perform(delete("/api/stocks/KHONGCO").with(asAdmin()))
           .andExpect(status().isNotFound());
    }

    @Test
    void user_cannotUseAdminApi_403_butAdminCan() throws Exception {
        mvc.perform(get("/api/admin/users/an/orders").with(asUser("binh"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/users/an/orders").with(asAdmin())).andExpect(status().isOk());
    }

    // ─── IDOR: không đụng được dữ liệu của người khác ───

    @Test
    void an_cannotCancelBinhsOrder_404() throws Exception {
        Long binhsOrderId = jdbc.queryForObject("""
            SELECT o.id FROM orders o JOIN users u ON u.id = o.user_id
            WHERE u.username = 'binh' ORDER BY o.id LIMIT 1""", Long.class);

        mvc.perform(post("/api/me/orders/" + binhsOrderId + "/cancel").with(asUser("an")))
           .andExpect(status().isNotFound());   // 404, không phải 403: không tiết lộ lệnh đó có tồn tại
    }

    @Test
    void me_returnsCallerFromToken_notFromUrl() throws Exception {
        mvc.perform(get("/api/me").with(asUser("an")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.username").value("an"));
    }

    // ─── Luồng thật: đăng nhập → dùng token → refresh token nằm trong cookie HttpOnly ───

    @Test
    void realLogin_thenUseAccessToken() throws Exception {
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"binh\",\"password\":\"matkhau123\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.refreshToken").doesNotExist())    // refresh token KHÔNG nằm trong body
            .andReturn().getResponse();

        String setCookie = login.getHeader("Set-Cookie");
        assertThat(setCookie).startsWith("refresh_token=").contains("HttpOnly", "SameSite=Strict", "Path=/api/auth");

        String accessToken = login.getContentAsString().replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + accessToken))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.username").value("binh"));
    }

    // ─── công cụ: giả lập token của user / admin ───

    private static JwtRequestPostProcessor asUser(String username) {
        return jwt().jwt(j -> j.subject(username)).authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    private static JwtRequestPostProcessor asAdmin() {
        return jwt().jwt(j -> j.subject("admin")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}
