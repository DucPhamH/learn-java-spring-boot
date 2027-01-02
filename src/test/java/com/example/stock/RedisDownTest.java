package com.example.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.example.stock.auth.JwtService;
import com.example.stock.order.OrderPlacementService;
import com.example.stock.order.OrderSide;
import com.example.stock.order.OrderStatus;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.stock.Stock;
import com.example.stock.support.PostgresOnlyTestConfig;
import com.example.stock.support.TestData;
import com.example.stock.user.User;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tuần 7 – Ngày 7: Redis CHẾT (trỏ tới cổng 1, không có gì ở đó) → app vẫn phải chạy, chỉ mất các tính năng phụ.
 * Mỗi request phải trả lời NHANH (không treo chờ Redis).
 */
@SpringBootTest(properties = {"spring.data.redis.host=localhost", "spring.data.redis.port=1"})
@AutoConfigureMockMvc
@Import(PostgresOnlyTestConfig.class)
class RedisDownTest {

    @Autowired MockMvc mvc;
    @Autowired OrderPlacementService placement;
    @Autowired JwtService jwtService;
    @Autowired TestData testData;

    @Test
    void publicReads_fallBackToPostgres() throws Exception {
        Stock stock = testData.newStock(100_000);
        long start = System.nanoTime();

        int price = mvc.perform(get("/api/stocks/" + stock.getSymbol())).andReturn().getResponse().getStatus();
        int book = mvc.perform(get("/api/stocks/" + stock.getSymbol() + "/orderbook")).andReturn().getResponse().getStatus();

        assertThat(price).isEqualTo(200);
        assertThat(book).isEqualTo(200);
        assertThat((System.nanoTime() - start) / 1_000_000).as("ms").isLessThan(3_000);
    }

    @Test
    void login_andAuthenticatedRequests_stillWork() throws Exception {
        User u = testData.newUser(0);
        String body = "{\"username\":\"" + u.getUsername() + "\",\"password\":\"%s\"}";

        assertThat(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(body.formatted("sai"))).andReturn().getResponse().getStatus()).isEqualTo(401);   // rate limit: cho qua
        assertThat(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(body.formatted(TestData.PASSWORD))).andReturn().getResponse().getStatus()).isEqualTo(200);

        String token = jwtService.createAccessToken(u);
        assertThat(mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
            .andReturn().getResponse().getStatus()).isEqualTo(200);                                   // bảng đen: cho qua
    }

    @Test
    void placingAndMatchingOrders_unaffected() {
        Stock stock = testData.newStock(100_000);
        User seller = testData.newUser(0);
        testData.giveShares(seller, stock.getSymbol(), 10);
        User buyer = testData.newUser(10_000_000);

        placement.place(seller.getUsername(), UUID.randomUUID().toString(),
            new PlaceOrderRequest(stock.getSymbol(), OrderSide.SELL, 10, 101_000));
        var buy = placement.place(buyer.getUsername(), UUID.randomUUID().toString(),
            new PlaceOrderRequest(stock.getSymbol(), OrderSide.BUY, 10, 101_000));

        assertThat(buy.order().status()).isEqualTo(OrderStatus.FILLED);        // tiền, lệnh, khớp: chỉ dùng Postgres
        assertThat(testData.balanceOf(seller.getUsername())).isEqualTo(1_010_000);
    }
}
