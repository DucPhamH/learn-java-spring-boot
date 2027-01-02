package com.example.stock.realtime;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.stock.auth.JwtService;
import com.example.stock.matching.TradeExecuted;
import com.example.stock.order.OrderStatus;
import com.example.stock.order.OrderPlacementService;
import com.example.stock.order.OrderSide;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.stock.Stock;
import com.example.stock.support.StompTestClient;
import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tuần 6, Ngày 5: mở kết nối WebSocket THẬT tới server (như trình duyệt), đăng ký kênh giá khớp,
 * đặt lệnh → kiểm tra tin có tới không.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)   // chạy server thật trên cổng ngẫu nhiên
@Import(TestcontainersConfig.class)
class TradeBroadcastTest {

    @LocalServerPort int port;
    @Autowired OrderPlacementService placement;
    @Autowired ApplicationEventPublisher events;
    @Autowired TransactionTemplate tx;
    @Autowired TestData testData;
    @Autowired JwtService jwtService;

    StompTestClient ws;          // một người xem bảng giá (đã đăng nhập)
    Stock stock;

    @BeforeEach
    void connect() throws Exception {
        String token = jwtService.createAccessToken(testData.newUser(0));   // từ Ngày 6: kết nối phải có token
        ws = new StompTestClient().connect(port, token);
        stock = testData.newStock(100_000);
    }

    @AfterEach
    void disconnect() {
        ws.close();
    }

    @Test
    void matchedOrders_everySubscriberGetsOneTradeMessage() throws Exception {
        BlockingQueue<Map<String, Object>> inbox = ws.subscribe("/topic/trades/" + stock.getSymbol());
        User seller = testData.newUser(0);
        testData.giveShares(seller, stock.getSymbol(), 100);
        place(seller, OrderSide.SELL, 100, 102_000);
        place(testData.newUser(50_000_000), OrderSide.BUY, 40, 102_500);     // khớp 40 ở giá 102.000

        Map<String, Object> msg = inbox.poll(5, TimeUnit.SECONDS);

        assertThat(msg).isNotNull();
        assertThat(msg).containsEntry("symbol", stock.getSymbol())
            .containsEntry("price", 102_000)
            .containsEntry("quantity", 40);
        assertThat(msg).doesNotContainKeys("buyer", "seller");               // kênh công khai: không lộ ai giao dịch
        assertThat(inbox.poll(500, TimeUnit.MILLISECONDS)).isNull();         // đúng MỘT tin cho một lần khớp
    }

    @Test
    void noMatch_noMessage() throws Exception {
        BlockingQueue<Map<String, Object>> inbox = ws.subscribe("/topic/trades/" + stock.getSymbol());

        place(testData.newUser(50_000_000), OrderSide.BUY, 10, 99_000);       // không có ai bán → không khớp

        assertThat(inbox.poll(1, TimeUnit.SECONDS)).isNull();
    }

    @Test
    void tradeOnOtherSymbol_notReceived() throws Exception {
        BlockingQueue<Map<String, Object>> inbox = ws.subscribe("/topic/trades/" + stock.getSymbol());
        Stock other = testData.newStock(50_000);
        User seller = testData.newUser(0);
        testData.giveShares(seller, other.getSymbol(), 10);
        placeOn(other, seller, OrderSide.SELL, 10, 50_000);
        placeOn(other, testData.newUser(10_000_000), OrderSide.BUY, 10, 50_000);   // khớp ở mã KHÁC

        assertThat(inbox.poll(1, TimeUnit.SECONDS)).isNull();                 // đang xem mã này thì không nhận tin mã kia
    }

    @Test
    void eventInRolledBackTransaction_neverBroadcast_committedOneIs() throws Exception {
        BlockingQueue<Map<String, Object>> inbox = ws.subscribe("/topic/trades/" + stock.getSymbol());

        // Phát sự kiện trong một transaction rồi ROLLBACK (giả lập khớp lệnh lỗi giữa chừng)
        tx.executeWithoutResult(status -> {
            events.publishEvent(fakeTrade(1L));
            status.setRollbackOnly();
        });
        assertThat(inbox.poll(1, TimeUnit.SECONDS)).as("rollback → không được gửi").isNull();

        // Đối chứng: cùng việc đó nhưng COMMIT thì tin được gửi
        tx.executeWithoutResult(status -> events.publishEvent(fakeTrade(2L)));
        Map<String, Object> msg = inbox.poll(5, TimeUnit.SECONDS);
        assertThat(msg).as("commit → được gửi").isNotNull().containsEntry("tradeId", 2);
    }

    // ---- helpers ----

    private void place(User u, OrderSide side, int qty, long price) {
        placeOn(stock, u, side, qty, price);
    }

    private void placeOn(Stock s, User u, OrderSide side, int qty, long price) {
        placement.place(u.getUsername(), UUID.randomUUID().toString(),
            new PlaceOrderRequest(s.getSymbol(), side, qty, price));
    }

    private TradeExecuted fakeTrade(Long id) {
        var buy = new TradeExecuted.OrderFill(0L, "x", OrderSide.BUY, 1, 1, OrderStatus.FILLED);
        var sell = new TradeExecuted.OrderFill(0L, "y", OrderSide.SELL, 1, 1, OrderStatus.FILLED);
        return new TradeExecuted(id, stock.getSymbol(), 100_000, 1, buy, sell, Instant.now());
    }
}
