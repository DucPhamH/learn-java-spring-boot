package com.example.stock.orderbook;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.stock.order.OrderPlacementService;
import com.example.stock.order.OrderService;
import com.example.stock.order.OrderSide;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.stock.Stock;
import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Tuần 7 – Ngày 3: bảng giá nằm trong Redis, được ghi mới SAU COMMIT mỗi khi sổ lệnh đổi. */
@SpringBootTest
@Import(TestcontainersConfig.class)
class OrderBookCacheTest {

    @Autowired OrderBookService orderBookService;
    @Autowired OrderPlacementService placement;
    @Autowired OrderService orderService;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired TestData testData;

    Stock stock;
    String key;

    @BeforeEach
    void setUp() {
        stock = testData.newStock(100_000);
        key = "orderbook::" + stock.getSymbol();
    }

    @Test
    void secondReadComesFromRedis() {
        long orderId = place(seller(100), OrderSide.SELL, 100, 101_000);
        orderBookService.snapshot(stock.getSymbol());                       // có trong Redis

        // Hủy thẳng trong DB (không qua OrderService → không có sự kiện) → cache không biết
        jdbc.update("UPDATE orders SET status = 'CANCELLED' WHERE id = ?", orderId);

        assertThat(orderBookService.snapshot(stock.getSymbol()).asks())
            .as("vẫn thấy lệnh bán → kết quả lấy từ Redis, không đọc Postgres")
            .hasSize(1);
    }

    @Test
    void placingOrder_rewritesCacheAfterCommit_beforeAnyoneReads() {
        orderBookService.snapshot(stock.getSymbol());                       // cache = bảng giá trống
        assertThat(redis.opsForValue().get(key)).contains("\"asks\":[]");

        place(seller(100), OrderSide.SELL, 100, 101_000);

        // Chưa ai gọi snapshot(), nhưng Redis ĐÃ có bảng giá mới → do OrderBookBroadcaster ghi sau COMMIT
        assertThat(redis.opsForValue().get(key)).contains("{\"price\":101000,\"quantity\":100}");
        assertThat(redis.getExpire(key)).isBetween(1L, 30L);
    }

    @Test
    void rolledBackCancel_doesNotTouchCache() {
        User s = seller(100);
        long orderId = place(s, OrderSide.SELL, 100, 101_000);
        String before = redis.opsForValue().get(key);
        assertThat(before).contains("101000");

        // Hủy lệnh (có phát OrderBookChanged) rồi ROLLBACK → lệnh vẫn còn → cache phải giữ nguyên
        tx.executeWithoutResult(status -> {
            orderService.cancelOrder(s.getUsername(), orderId);
            status.setRollbackOnly();
        });

        assertThat(redis.opsForValue().get(key)).isEqualTo(before);
        assertThat(orderBookService.snapshot(stock.getSymbol()).asks()).hasSize(1);
    }

    private User seller(int shares) {
        User u = testData.newUser(0);
        testData.giveShares(u, stock.getSymbol(), shares);
        return u;
    }

    private long place(User u, OrderSide side, int qty, long price) {
        return placement.place(u.getUsername(), UUID.randomUUID().toString(),
            new PlaceOrderRequest(stock.getSymbol(), side, qty, price)).order().id();
    }
}
