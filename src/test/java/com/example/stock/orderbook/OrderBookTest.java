package com.example.stock.orderbook;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.stock.auth.JwtService;
import com.example.stock.order.OrderPlacementService;
import com.example.stock.order.OrderService;
import com.example.stock.order.OrderSide;
import com.example.stock.order.PriceLevel;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.stock.Stock;
import com.example.stock.support.StompTestClient;
import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/** Tuần 6, Ngày 7: bảng giá (3 mức tốt nhất mỗi phía) qua REST và WebSocket. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class OrderBookTest {

    @LocalServerPort int port;
    @Autowired OrderBookService orderBookService;
    @Autowired OrderPlacementService placement;
    @Autowired OrderService orderService;
    @Autowired JwtService jwtService;
    @Autowired TestData testData;

    Stock stock;

    @BeforeEach
    void setUp() {
        stock = testData.newStock(100_000);
    }

    @Test
    void levelsAreGroupedByPrice_onlyUnfilledPart_cancelledExcluded_top3() {
        User s1 = seller(500), s2 = seller(500);
        place(s1, OrderSide.SELL, 100, 101_000);
        place(s2, OrderSide.SELL, 50, 101_000);          // cùng giá → gộp: 150
        place(s1, OrderSide.SELL, 10, 102_000);
        place(s2, OrderSide.SELL, 10, 103_000);
        place(s1, OrderSide.SELL, 10, 104_000);          // mức thứ 4 → không hiện
        long cancelled = place(s2, OrderSide.SELL, 99, 100_500);
        orderService.cancelOrder(s2.getUsername(), cancelled);                       // đã hủy → không tính
        place(testData.newUser(50_000_000), OrderSide.BUY, 30, 100_000);              // không khớp (100.000 < 101.000)
        place(testData.newUser(50_000_000), OrderSide.BUY, 40, 99_000);

        OrderBookSnapshot book = orderBookService.snapshot(stock.getSymbol());

        assertThat(book.asks()).containsExactly(
            new PriceLevel(101_000, 150), new PriceLevel(102_000, 10), new PriceLevel(103_000, 10));
        assertThat(book.bids()).containsExactly(new PriceLevel(100_000, 30), new PriceLevel(99_000, 40));
    }

    @Test
    void partiallyFilledOrder_showsOnlyRemaining_lastPriceUpdated() {
        place(seller(100), OrderSide.SELL, 100, 101_000);
        place(testData.newUser(50_000_000), OrderSide.BUY, 30, 101_000);             // khớp 30, còn 70

        OrderBookSnapshot book = orderBookService.snapshot(stock.getSymbol());

        assertThat(book.asks()).containsExactly(new PriceLevel(101_000, 70));
        assertThat(book.bids()).isEmpty();
        assertThat(book.lastPrice()).isEqualTo(101_000);
    }

    @Test
    void restEndpoint_isPublic() throws Exception {
        place(seller(100), OrderSide.SELL, 100, 101_000);

        var res = HttpClient.newHttpClient().send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/stocks/" + stock.getSymbol() + "/orderbook")).build(),
            HttpResponse.BodyHandlers.ofString());                                    // KHÔNG gửi token

        assertThat(res.statusCode()).isEqualTo(200);
        assertThat(res.body()).contains("\"asks\":[{\"price\":101000,\"quantity\":100}]");
    }

    @Test
    void newOrder_pushesFreshSnapshotOverWebSocket() throws Exception {
        try (var ws = new StompTestClient().connect(port, jwtService.createAccessToken(testData.newUser(0)))) {
            BlockingQueue<Map<String, Object>> inbox = ws.subscribe("/topic/orderbook/" + stock.getSymbol());

            place(seller(100), OrderSide.SELL, 100, 101_000);

            Map<String, Object> msg = inbox.poll(5, TimeUnit.SECONDS);
            assertThat(msg).isNotNull().containsEntry("symbol", stock.getSymbol());
            assertThat(msg.get("asks")).isEqualTo(List.of(Map.of("price", 101_000, "quantity", 100)));
        }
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
