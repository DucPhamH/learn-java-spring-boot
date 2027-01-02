package com.example.stock.stock;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.stock.order.OrderPlacementService;
import com.example.stock.order.OrderSide;
import com.example.stock.order.dto.PlaceOrderRequest;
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

/** Tuần 7 – Ngày 2: giá cổ phiếu được cache trong Redis, và cache phải bị xóa mỗi khi giá đổi. */
@SpringBootTest
@Import(TestcontainersConfig.class)
class StockCacheTest {

    @Autowired StockService stockService;
    @Autowired OrderPlacementService placement;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestData testData;

    Stock stock;
    String symbol;

    @BeforeEach
    void setUp() {
        stock = testData.newStock(100_000);
        symbol = stock.getSymbol();
    }

    @Test
    void secondReadComesFromRedis_notFromPostgres() {
        stockService.findBySymbol(symbol);                                   // lần 1: đọc Postgres, lưu Redis
        assertThat(redis.opsForValue().get("stock::" + symbol))
            .isEqualTo("{\"symbol\":\"" + symbol + "\",\"price\":100000}");
        assertThat(redis.getExpire("stock::" + symbol)).isBetween(1L, 60L);  // có TTL

        // Sửa thẳng trong DB, KHÔNG qua StockService → cache không biết
        jdbc.update("UPDATE stocks SET price = 1 WHERE symbol = ?", symbol);

        // Lần 2 vẫn ra 100.000 → chứng minh kết quả lấy từ Redis, hàm không chạy
        assertThat(stockService.findBySymbol(symbol).price()).isEqualTo(100_000);
    }

    @Test
    void adminUpdatePrice_evictsCache() {
        stockService.findBySymbol(symbol);                          // cache = 100.000
        stockService.updatePrice(symbol, 120_000);                  // @CacheEvict

        assertThat(redis.hasKey("stock::" + symbol)).isFalse();
        assertThat(stockService.findBySymbol(symbol).price()).isEqualTo(120_000);
    }

    @Test
    void tradeChangesPrice_evictsCache() {
        stockService.findBySymbol(symbol);                          // cache = 100.000

        // Khớp một lệnh ở giá 101.000 → bộ khớp gọi stock.changePrice(101_000) trong SettlementService
        User seller = testData.newUser(0);
        testData.giveShares(seller, symbol, 10);
        User buyer = testData.newUser(10_000_000);
        place(seller, OrderSide.SELL, 10, 101_000);
        place(buyer, OrderSide.BUY, 10, 101_000);

        assertThat(stockService.findBySymbol(symbol).price())
            .as("giá sau khi khớp phải là giá khớp, không phải giá cũ trong cache")
            .isEqualTo(101_000);
    }

    private void place(User u, OrderSide side, int qty, long price) {
        placement.place(u.getUsername(), UUID.randomUUID().toString(),
            new PlaceOrderRequest(symbol, side, qty, price));
    }
}
