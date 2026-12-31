package com.example.stock.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.stock.holding.exception.InsufficientSharesException;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;
import com.example.stock.user.exception.InsufficientBalanceException;
import com.example.stock.support.TestcontainersConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Test ĐỒNG THỜI: bắn nhiều lệnh cùng lúc vào cùng một ví / danh mục, kiểm tra không bao giờ sai.
 * Đây là phiên bản tự động của scripts/race*.sh.
 *
 * ⚠️ Chạy trên database dev (PostgreSQL trong Docker phải đang chạy).
 *    Test tự dọn dữ liệu của nó. Tuần 6 sẽ chuyển sang Testcontainers (DB riêng, sạch cho mỗi lần test).
 */
@SpringBootTest
@Import(TestcontainersConfig.class)   // DB riêng cho test (Testcontainers), không dùng DB dev
class OrderConcurrencyTest {

    private static final long BUY_PRICE = 10_000_000;   // giá đánh dấu lệnh mua test
    private static final long SELL_PRICE = 99_999;      // giá đánh dấu lệnh bán test

    @Autowired OrderPlacementService placementService;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    @AfterEach
    void resetTestData() {
        jdbc.update("DELETE FROM orders WHERE price IN (?, ?)", BUY_PRICE, SELL_PRICE);
        jdbc.update("UPDATE users SET balance = 50000000 WHERE username = 'binh'");
        jdbc.update("""
            UPDATE holdings SET quantity = 100
            WHERE user_id = (SELECT id FROM users WHERE username = 'an')
              AND stock_id = (SELECT id FROM stocks WHERE symbol = 'FPT')""");
    }

    @Test
    void tenParallelBuys_neverSpendMoreThanBalance() throws Exception {
        // binh có 50 triệu, mỗi lệnh 10 triệu → đúng 5 lệnh được nhận
        var req = new PlaceOrderRequest("FPT", OrderSide.BUY, 1, BUY_PRICE);

        List<Object> results = runConcurrently(10, () -> placementService.placeWithRetry("binh", newKey(), req));

        assertThat(count(results, PlaceOrderResponse.class)).as(summary(results)).isEqualTo(5);
        assertThat(count(results, InsufficientBalanceException.class)).as(summary(results)).isEqualTo(5);
        assertThat(balanceOf("binh")).isZero();
        assertThat(countOrders("binh", BUY_PRICE)).isEqualTo(5);
    }

    @Test
    void tenParallelSells_neverSellMoreThanHeld() throws Exception {
        // an có 100 FPT, mỗi lệnh bán 20 → đúng 5 lệnh được nhận
        var req = new PlaceOrderRequest("FPT", OrderSide.SELL, 20, SELL_PRICE);

        List<Object> results = runConcurrently(10, () -> placementService.placeWithRetry("an", newKey(), req));

        assertThat(count(results, PlaceOrderResponse.class)).as(summary(results)).isEqualTo(5);
        assertThat(count(results, InsufficientSharesException.class)).as(summary(results)).isEqualTo(5);
        assertThat(fptHeldByAn()).isZero();
    }

    @Test
    void tenParallelRequestsWithSameKey_createExactlyOneOrder() throws Exception {
        // 10 request giống hệt nhau, CÙNG Idempotency-Key → 1 lệnh, trừ tiền 1 lần
        var req = new PlaceOrderRequest("FPT", OrderSide.BUY, 1, BUY_PRICE);
        String sameKey = newKey();

        List<Object> results = runConcurrently(10, () -> placementService.placeWithRetry("binh", sameKey, req));

        List<PlaceOrderResponse> responses = results.stream()
            .filter(PlaceOrderResponse.class::isInstance).map(PlaceOrderResponse.class::cast).toList();
        assertThat(responses).hasSize(10);                                            // không request nào lỗi
        assertThat(responses).filteredOn(r -> !r.replayed()).hasSize(1);              // đúng 1 lần tạo mới
        assertThat(responses).extracting(r -> r.order().id()).containsOnly(responses.getFirst().order().id());
        assertThat(countOrders("binh", BUY_PRICE)).isEqualTo(1);
        assertThat(balanceOf("binh")).isEqualTo(40_000_000);
    }

    // ───────────────────────── công cụ hỗ trợ ─────────────────────────

    /**
     * Chạy cùng một việc trên n thread CÙNG LÚC.
     * Trả về kết quả của từng thread: giá trị trả về, hoặc exception nếu thread đó lỗi.
     */
    private List<Object> runConcurrently(int n, Callable<?> task) throws Exception {
        CountDownLatch startGun = new CountDownLatch(1);       // vạch xuất phát: giữ mọi thread lại
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Object>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                futures.add(pool.submit(() -> {
                    startGun.await();                          // chờ tiếng súng
                    try {
                        return task.call();
                    } catch (Exception e) {
                        return e;                              // lỗi cũng là một "kết quả" để đếm
                    }
                }));
            }
            startGun.countDown();                              // bắn! n thread chạy cùng lúc

            List<Object> results = new ArrayList<>();
            for (Future<Object> f : futures) {
                results.add(f.get());                          // chờ từng thread xong
            }
            return results;
        }
    }

    /** Mô tả kết quả để in khi test đỏ, ví dụ: {PlaceOrderResponse=5, InsufficientBalanceException=5} */
    private static String summary(List<Object> results) {
        return "kết quả: " + results.stream().collect(java.util.stream.Collectors.groupingBy(
            r -> r.getClass().getSimpleName(), java.util.TreeMap::new, java.util.stream.Collectors.counting()));
    }

    private static long count(List<Object> results, Class<?> type) {
        return results.stream().filter(type::isInstance).count();
    }

    private static String newKey() {
        return UUID.randomUUID().toString();
    }

    private long balanceOf(String username) {
        return jdbc.queryForObject("SELECT balance FROM users WHERE username = ?", Long.class, username);
    }

    private long countOrders(String username, long price) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM orders o JOIN users u ON u.id = o.user_id
            WHERE u.username = ? AND o.price = ?""", Long.class, username, price);
    }

    private int fptHeldByAn() {
        return jdbc.queryForObject("""
            SELECT h.quantity FROM holdings h
            JOIN users u ON u.id = h.user_id JOIN stocks s ON s.id = h.stock_id
            WHERE u.username = 'an' AND s.symbol = 'FPT'""", Integer.class);
    }
}
