package com.example.stock.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.stock.order.OrderPlacementService;
import com.example.stock.order.OrderService;
import com.example.stock.order.OrderSide;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;
import com.example.stock.stock.Stock;
import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * TEST BẤT BIẾN (Tuần 6, Ngày 4).
 *
 * Không kiểm tra từng con số ("lệnh A phải khớp với lệnh B"), vì với 200 lệnh ngẫu nhiên chạy song song
 * thì không ai biết trước thứ tự. Thay vào đó kiểm tra những điều LUÔN PHẢI ĐÚNG, dù chuyện gì xảy ra:
 *
 *   1. Tổng tiền   = Σ số dư  + Σ tiền đang giữ trong lệnh MUA còn mở        → không đổi
 *   2. Tổng cổ phiếu = Σ danh mục + Σ cổ phiếu đang giữ trong lệnh BÁN còn mở → không đổi
 *   3. Mỗi lệnh: filled_quantity = tổng khối lượng các trade của lệnh đó
 *   4. Mỗi trade: giá bán ≤ giá khớp ≤ giá mua
 *   5. Sổ lệnh không còn "chéo": giá mua tốt nhất < giá bán tốt nhất
 *
 * Bất kỳ lỗi nào làm sai tiền (quên hoàn chênh lệch, khớp một lệnh hai lần, hủy rồi vẫn khớp...)
 * đều làm lệch ít nhất một bất biến. Ngân hàng / công ty chứng khoán dùng đúng ý này khi đối soát cuối ngày.
 */
@SpringBootTest
@Import(TestcontainersConfig.class)
class MatchingInvariantTest {

    private static final Logger log = LoggerFactory.getLogger(MatchingInvariantTest.class);

    private static final int TRADERS_PER_SIDE = 10;
    private static final long MONEY_EACH = 100_000_000;     // mỗi người mua có 100 triệu
    private static final int SHARES_EACH = 1_000;           // mỗi người bán có 1.000 cổ phiếu
    private static final int ORDERS = 200;

    @Autowired OrderPlacementService placement;
    @Autowired OrderService orderService;
    @Autowired MatchingService matchingService;
    @Autowired TestData testData;
    @Autowired JdbcTemplate jdbc;

    Stock stock;
    List<User> buyers;
    List<User> sellers;

    @BeforeEach
    void setUp() {
        stock = testData.newStock(100_000);                  // sổ lệnh riêng, trống
        buyers = new ArrayList<>();
        sellers = new ArrayList<>();
        for (int i = 0; i < TRADERS_PER_SIDE; i++) {
            buyers.add(testData.newUser(MONEY_EACH));
            User s = testData.newUser(0);
            testData.giveShares(s, stock.getSymbol(), SHARES_EACH);
            sellers.add(s);
        }
    }

    @RepeatedTest(5)
    void twoHundredRandomOrdersInParallel_keepAllInvariants() throws Exception {
        long seed = System.nanoTime();
        log.info("seed = {} (dùng lại seed này để tái hiện nếu test đỏ)", seed);
        Random random = new Random(seed);

        // Chuẩn bị 200 việc ngẫu nhiên TRƯỚC (Random không an toàn khi nhiều thread dùng chung)
        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < ORDERS; i++) {
            boolean buy = random.nextBoolean();
            User u = (buy ? buyers : sellers).get(random.nextInt(TRADERS_PER_SIDE));
            long price = 99_000 + 500L * random.nextInt(5);          // 99.000 / 99.500 / ... / 101.000
            int qty = 1 + random.nextInt(50);
            boolean cancelAfter = random.nextInt(5) == 0;            // 20% lệnh bị hủy ngay sau khi đặt
            var req = new PlaceOrderRequest(stock.getSymbol(), buy ? OrderSide.BUY : OrderSide.SELL, qty, price);
            tasks.add(() -> {
                PlaceOrderResponse placed = placement.place(u.getUsername(), UUID.randomUUID().toString(), req);
                if (cancelAfter) {
                    orderService.cancelOrder(u.getUsername(), placed.order().id());   // có thể chen ngang lúc đang khớp
                }
                return placed;
            });
        }

        List<Object> results = runConcurrently(tasks);
        log.info("Kết quả 200 việc: {}", summary(results));

        // Một lần khớp có thể lỗi (vd chờ khóa quá lâu) → lệnh vẫn nằm chờ. Ngoài đời lệnh kế tiếp sẽ khớp nốt;
        // ở đây gọi bộ khớp thêm một lần cho chắc, rồi mới kiểm tra.
        matchingService.match(stock.getSymbol());

        assertMoneyConserved();
        assertSharesConserved();
        assertFilledQuantityMatchesTrades();
        assertTradePricesWithinOrderPrices();
        assertBookNotCrossed();
    }

    // ───────────────────────── các bất biến ─────────────────────────

    private void assertMoneyConserved() {
        long balances = sumLong("SELECT COALESCE(SUM(balance), 0) FROM users WHERE id IN " + ids(buyers, sellers));
        long held = sumLong("""
            SELECT COALESCE(SUM((quantity - filled_quantity) * price), 0) FROM orders
            WHERE stock_id = ? AND side = 'BUY' AND status IN ('PENDING', 'PARTIALLY_FILLED')
            """, stock.getId());
        assertThat(balances + held).as("số dư %d + tiền đang giữ %d", balances, held)
            .isEqualTo(TRADERS_PER_SIDE * MONEY_EACH);
    }

    private void assertSharesConserved() {
        long inPortfolios = sumLong("SELECT COALESCE(SUM(quantity), 0) FROM holdings WHERE stock_id = ?", stock.getId());
        long held = sumLong("""
            SELECT COALESCE(SUM(quantity - filled_quantity), 0) FROM orders
            WHERE stock_id = ? AND side = 'SELL' AND status IN ('PENDING', 'PARTIALLY_FILLED')
            """, stock.getId());
        assertThat(inPortfolios + held).as("danh mục %d + cổ phiếu đang giữ %d", inPortfolios, held)
            .isEqualTo((long) TRADERS_PER_SIDE * SHARES_EACH);
    }

    private void assertFilledQuantityMatchesTrades() {
        // Lệnh nào có filled_quantity KHÁC tổng khối lượng trade của nó → liệt kê ra (mong đợi: không có)
        List<Long> wrong = jdbc.queryForList("""
            SELECT o.id FROM orders o
            LEFT JOIN trades t ON t.buy_order_id = o.id OR t.sell_order_id = o.id
            WHERE o.stock_id = ?
            GROUP BY o.id, o.filled_quantity
            HAVING o.filled_quantity <> COALESCE(SUM(t.quantity), 0)
            """, Long.class, stock.getId());
        assertThat(wrong).as("lệnh có filled_quantity lệch với bảng trades").isEmpty();
    }

    private void assertTradePricesWithinOrderPrices() {
        long bad = sumLong("""
            SELECT COUNT(*) FROM trades t
            JOIN orders b ON b.id = t.buy_order_id
            JOIN orders s ON s.id = t.sell_order_id
            WHERE t.stock_id = ? AND NOT (s.price <= t.price AND t.price <= b.price)
            """, stock.getId());
        assertThat(bad).as("trade có giá khớp nằm ngoài [giá bán, giá mua]").isZero();
    }

    private void assertBookNotCrossed() {
        Long bestBid = jdbc.queryForObject("""
            SELECT MAX(price) FROM orders
            WHERE stock_id = ? AND side = 'BUY' AND status IN ('PENDING', 'PARTIALLY_FILLED')
            """, Long.class, stock.getId());
        Long bestAsk = jdbc.queryForObject("""
            SELECT MIN(price) FROM orders
            WHERE stock_id = ? AND side = 'SELL' AND status IN ('PENDING', 'PARTIALLY_FILLED')
            """, Long.class, stock.getId());
        long trades = sumLong("SELECT COUNT(*) FROM trades WHERE stock_id = ?", stock.getId());
        log.info("Sau cùng: {} trade, giá mua tốt nhất {}, giá bán tốt nhất {}", trades, bestBid, bestAsk);
        if (bestBid != null && bestAsk != null) {
            assertThat(bestBid).as("sổ lệnh còn chéo → bộ khớp bỏ sót").isLessThan(bestAsk);
        }
    }

    // ───────────────────────── công cụ ─────────────────────────

    private long sumLong(String sql, Object... args) {
        Long v = jdbc.queryForObject(sql, Long.class, args);
        return v == null ? 0 : v;
    }

    @SafeVarargs
    private static String ids(List<User>... groups) {
        return "(" + java.util.Arrays.stream(groups).flatMap(List::stream)
            .map(u -> u.getId().toString()).collect(Collectors.joining(",")) + ")";
    }

    /** Chạy mọi việc CÙNG LÚC (giống OrderConcurrencyTest); lỗi cũng là một kết quả. */
    private static List<Object> runConcurrently(List<Callable<Object>> tasks) throws Exception {
        CountDownLatch startGun = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Object>> futures = new ArrayList<>();
            for (Callable<Object> task : tasks) {
                futures.add(pool.submit(() -> {
                    startGun.await();
                    try {
                        return task.call();
                    } catch (Exception e) {
                        return e;
                    }
                }));
            }
            startGun.countDown();
            List<Object> results = new ArrayList<>();
            for (Future<Object> f : futures) {
                results.add(f.get());
            }
            return results;
        }
    }

    private static Map<String, Long> summary(List<Object> results) {
        return results.stream().collect(Collectors.groupingBy(
            r -> r.getClass().getSimpleName(), TreeMap::new, Collectors.counting()));
    }
}
