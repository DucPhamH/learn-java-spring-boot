package com.example.stock.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.stock.holding.HoldingRepository;
import com.example.stock.holding.exception.InsufficientSharesException;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;
import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;
import com.example.stock.user.exception.InsufficientBalanceException;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Test ĐỒNG THỜI: bắn nhiều lệnh cùng lúc vào cùng một ví / danh mục, kiểm tra không bao giờ sai.
 *
 * Mỗi test tạo USER RIÊNG (TestData.newUser) → không cần reset dữ liệu của an / binh,
 * không phụ thuộc test khác, chạy theo thứ tự nào cũng đúng.
 *
 * KHÔNG dùng @Transactional trên test: các thread chạy transaction RIÊNG và commit thật,
 * transaction của test không rollback được chúng (Tuần 5, Ngày 5).
 */
@SpringBootTest
@Import(TestcontainersConfig.class)   // DB riêng cho test (Testcontainers), không dùng DB dev
class OrderConcurrencyTest {

    @Autowired OrderPlacementService placementService;
    @Autowired HoldingRepository holdingRepository;
    @Autowired TestData testData;

    @Test
    void tenParallelBuys_neverSpendMoreThanBalance() throws Exception {
        User u = testData.newUser(50_000_000);                        // 50 triệu, mỗi lệnh 10 triệu → đúng 5 lệnh
        String symbol = testData.newStock(100_000).getSymbol();       // mã riêng: không khớp nhầm lệnh của test khác
        var req = new PlaceOrderRequest(symbol, OrderSide.BUY, 1, 10_000_000);

        List<Object> results = runConcurrently(10, () -> placementService.place(u.getUsername(), newKey(), req));

        assertThat(count(results, PlaceOrderResponse.class)).as(summary(results)).isEqualTo(5);
        assertThat(count(results, InsufficientBalanceException.class)).as(summary(results)).isEqualTo(5);
        assertThat(testData.balanceOf(u.getUsername())).isZero();
    }

    @Test
    void tenParallelSells_neverSellMoreThanHeld() throws Exception {
        User u = testData.newUser(0);
        String symbol = testData.newStock(100_000).getSymbol();
        testData.giveShares(u, symbol, 100);                          // có 100 cổ phiếu, mỗi lệnh bán 20 → đúng 5 lệnh
        var req = new PlaceOrderRequest(symbol, OrderSide.SELL, 20, 99_999);

        List<Object> results = runConcurrently(10, () -> placementService.place(u.getUsername(), newKey(), req));

        assertThat(count(results, PlaceOrderResponse.class)).as(summary(results)).isEqualTo(5);
        assertThat(count(results, InsufficientSharesException.class)).as(summary(results)).isEqualTo(5);
        assertThat(holdingRepository.findByUser_UsernameOrderByStock_SymbolAsc(u.getUsername()).getFirst().getQuantity())
            .isZero();
    }

    @Test
    void tenParallelRequestsWithSameKey_createExactlyOneOrder() throws Exception {
        User u = testData.newUser(50_000_000);
        String symbol = testData.newStock(100_000).getSymbol();
        var req = new PlaceOrderRequest(symbol, OrderSide.BUY, 1, 10_000_000);
        String sameKey = newKey();

        List<Object> results = runConcurrently(10, () -> placementService.place(u.getUsername(), sameKey, req));

        List<PlaceOrderResponse> responses = results.stream()
            .filter(PlaceOrderResponse.class::isInstance).map(PlaceOrderResponse.class::cast).toList();
        assertThat(responses).as(summary(results)).hasSize(10);                      // không request nào lỗi
        assertThat(responses).filteredOn(r -> !r.replayed()).hasSize(1);             // đúng 1 lần tạo mới
        assertThat(responses).extracting(r -> r.order().id()).containsOnly(responses.getFirst().order().id());
        assertThat(testData.balanceOf(u.getUsername())).isEqualTo(40_000_000);       // trừ tiền đúng 1 lần
    }

    // ───────────────────────── công cụ hỗ trợ ─────────────────────────

    /** Chạy cùng một việc trên n thread CÙNG LÚC; trả về kết quả hoặc exception của từng thread. */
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
                results.add(f.get());
            }
            return results;
        }
    }

    /** Mô tả kết quả để in khi test đỏ, ví dụ: {PlaceOrderResponse=5, InsufficientBalanceException=5} */
    private static String summary(List<Object> results) {
        return "kết quả: " + results.stream().collect(Collectors.groupingBy(
            r -> r.getClass().getSimpleName(), TreeMap::new, Collectors.counting()));
    }

    private static long count(List<Object> results, Class<?> type) {
        return results.stream().filter(type::isInstance).count();
    }

    private static String newKey() {
        return UUID.randomUUID().toString();
    }
}
