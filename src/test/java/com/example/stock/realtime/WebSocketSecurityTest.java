package com.example.stock.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.stock.auth.JwtService;
import com.example.stock.order.OrderPlacementService;
import com.example.stock.order.OrderSide;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.stock.Stock;
import com.example.stock.support.StompTestClient;
import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** Tuần 6, Ngày 6: WebSocket phải có token hợp lệ; tin "lệnh của bạn vừa khớp" chỉ tới đúng chủ lệnh. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class WebSocketSecurityTest {

    @LocalServerPort int port;
    @Autowired JwtService jwtService;
    @Autowired OrderPlacementService placement;
    @Autowired TestData testData;

    @Test
    void connectWithoutToken_rejected() {
        try (var ws = new StompTestClient()) {
            assertThatThrownBy(() -> ws.connect(port, null)).isInstanceOf(Exception.class);
            assertThat(ws.isConnected()).isFalse();
        }
    }

    @Test
    void connectWithForgedToken_rejected() {
        String token = jwtService.createAccessToken(testData.newUser(0));
        String forged = token.substring(0, token.length() - 4) + (token.endsWith("AAAA") ? "BBBB" : "AAAA");   // sửa chữ ký

        try (var ws = new StompTestClient()) {
            assertThatThrownBy(() -> ws.connect(port, forged)).isInstanceOf(Exception.class);
            assertThat(ws.isConnected()).isFalse();
        }
    }

    @Test
    void connectWithValidToken_accepted() throws Exception {
        try (var ws = new StompTestClient().connect(port, tokenOf(testData.newUser(0)))) {
            assertThat(ws.isConnected()).isTrue();
        }
    }

    @Test
    void orderUpdate_goesOnlyToOwnersOfTheMatchedOrders() throws Exception {
        Stock stock = testData.newStock(100_000);
        User an = testData.newUser(50_000_000);
        User binh = testData.newUser(50_000_000);          // không dính gì tới lần khớp này
        User seller = testData.newUser(0);
        testData.giveShares(seller, stock.getSymbol(), 100);

        try (var anWs = new StompTestClient().connect(port, tokenOf(an));
             var binhWs = new StompTestClient().connect(port, tokenOf(binh));
             var sellerWs = new StompTestClient().connect(port, tokenOf(seller))) {
            // Cả ba cùng đăng ký MỘT đường dẫn giống hệt nhau
            BlockingQueue<Map<String, Object>> anInbox = anWs.subscribe("/user/queue/orders");
            BlockingQueue<Map<String, Object>> binhInbox = binhWs.subscribe("/user/queue/orders");
            BlockingQueue<Map<String, Object>> sellerInbox = sellerWs.subscribe("/user/queue/orders");

            place(seller, stock, OrderSide.SELL, 100, 100_000);
            long anOrderId = place(an, stock, OrderSide.BUY, 30, 100_000);   // khớp 30 giữa an và seller

            Map<String, Object> toAn = anInbox.poll(5, TimeUnit.SECONDS);
            assertThat(toAn).isNotNull()
                .containsEntry("orderId", (int) anOrderId)
                .containsEntry("side", "BUY")
                .containsEntry("tradeQuantity", 30)
                .containsEntry("status", "FILLED");

            Map<String, Object> toSeller = sellerInbox.poll(5, TimeUnit.SECONDS);
            assertThat(toSeller).isNotNull()
                .containsEntry("side", "SELL")
                .containsEntry("filledQuantity", 30)
                .containsEntry("status", "PARTIALLY_FILLED");

            assertThat(binhInbox.poll(1, TimeUnit.SECONDS)).as("binh không được thấy lệnh của người khác").isNull();
        }
    }

    @Test
    void subscribeToRawQueue_rejected() throws Exception {
        try (var ws = new StompTestClient().connect(port, tokenOf(testData.newUser(0)))) {
            // Thử đăng ký thẳng "hộp thư thật" của một kết nối khác → server từ chối và đóng kết nối
            ws.subscribe("/queue/orders-user" + UUID.randomUUID());
            Thread.sleep(500);
            assertThat(ws.isConnected()).isFalse();
        }
    }

    private String tokenOf(User u) {
        return jwtService.createAccessToken(u);
    }

    private long place(User u, Stock s, OrderSide side, int qty, long price) {
        return placement.place(u.getUsername(), UUID.randomUUID().toString(),
            new PlaceOrderRequest(s.getSymbol(), side, qty, price)).order().id();
    }
}
