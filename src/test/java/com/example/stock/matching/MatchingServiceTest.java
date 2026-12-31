package com.example.stock.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.example.stock.holding.HoldingRepository;
import com.example.stock.order.OrderPlacementService;
import com.example.stock.order.OrderService;
import com.example.stock.order.OrderRepository;
import com.example.stock.order.OrderSide;
import com.example.stock.order.OrderStatus;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;
import com.example.stock.order.exception.SelfTradeException;
import com.example.stock.stock.Stock;
import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.trade.Trade;
import com.example.stock.trade.TradeRepository;
import com.example.stock.user.User;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Tuần 6, Ngày 3: đặt lệnh qua OrderPlacementService.place (như API thật) → tự khớp. */
@SpringBootTest
@Import(TestcontainersConfig.class)
class MatchingServiceTest {

    @Autowired OrderPlacementService placement;
    @Autowired OrderRepository orderRepository;
    @Autowired HoldingRepository holdingRepository;
    @Autowired TradeRepository tradeRepository;
    @Autowired TestData testData;
    @Autowired OrderService orderService;

    Stock stock;

    @BeforeEach
    void setUp() {
        stock = testData.newStock(100_000);              // mã riêng, sổ lệnh trống
    }

    @Test
    void docExample_buy30AgainstSell100_partialFillAndRefund() {
        User binh = seller(100);
        User an = buyer(50_000_000);
        PlaceOrderResponse sell = place(binh, OrderSide.SELL, 100, 102_000);

        PlaceOrderResponse buy = place(an, OrderSide.BUY, 30, 102_500);

        // Response của an phản ánh trạng thái SAU khi khớp
        assertThat(buy.order().status()).isEqualTo(OrderStatus.FILLED);
        assertThat(buy.order().filledQuantity()).isEqualTo(30);
        assertThat(buy.balanceAfter()).isEqualTo(50_000_000 - 30 * 102_000);      // giữ 3.075.000, hoàn 15.000
        assertThat(sharesOf(an)).isEqualTo(30);
        var binhOrder = orderRepository.findById(sell.order().id()).orElseThrow();
        assertThat(binhOrder.getStatus()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(binhOrder.remaining()).isEqualTo(70);
        assertThat(testData.balanceOf(binh.getUsername())).isEqualTo(30 * 102_000);
    }

    @Test
    void oneBuySweepsSeveralSells_pricePriorityThenTimePriority() {
        User a = seller(100), b = seller(300), c = seller(200);
        long sellA = place(a, OrderSide.SELL, 100, 102_000).order().id();   // 102.000, đặt trước
        long sellB = place(b, OrderSide.SELL, 300, 102_000).order().id();   // 102.000, đặt sau
        long sellC = place(c, OrderSide.SELL, 200, 103_000).order().id();   // giá xấu hơn
        User chi = buyer(50_000_000);

        place(chi, OrderSide.BUY, 250, 102_500);

        List<Trade> trades = tradeRepository.findByStock_IdOrderByIdAsc(stock.getId());
        assertThat(trades).extracting(t -> t.getSellOrder().getId(), Trade::getQuantity, Trade::getPrice)
            .containsExactly(
                tuple(sellA, 100, 102_000L),     // A trước B (cùng giá, đặt trước)
                tuple(sellB, 150, 102_000L));
        assertThat(orderRepository.findById(sellB).orElseThrow().getStatus()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(orderRepository.findById(sellC).orElseThrow().getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(sharesOf(chi)).isEqualTo(250);
        assertThat(testData.balanceOf(chi.getUsername())).isEqualTo(50_000_000 - 250 * 102_000);
    }

    @Test
    void betterPriceWinsEvenIfPlacedLater() {
        User early = seller(100), late = seller(100);
        long expensive = place(early, OrderSide.SELL, 100, 102_000).order().id();
        long cheap = place(late, OrderSide.SELL, 100, 101_000).order().id();

        place(buyer(50_000_000), OrderSide.BUY, 100, 102_000);

        assertThat(orderRepository.findById(cheap).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(orderRepository.findById(expensive).orElseThrow().getStatus()).isEqualTo(OrderStatus.PENDING);
    }

    @Test
    void oneSellSweepsSeveralBuys_atEachBuyersPrice() {
        User x = buyer(50_000_000), y = buyer(50_000_000);
        place(x, OrderSide.BUY, 50, 103_000);
        place(y, OrderSide.BUY, 50, 102_000);
        User s = seller(100);

        PlaceOrderResponse sell = place(s, OrderSide.SELL, 100, 101_000);

        assertThat(sell.order().status()).isEqualTo(OrderStatus.FILLED);
        assertThat(sell.balanceAfter()).isEqualTo(50 * 103_000 + 50 * 102_000);   // giá của từng lệnh mua nằm sẵn
    }

    @Test
    void noCross_noTrade() {
        place(seller(100), OrderSide.SELL, 100, 102_000);

        PlaceOrderResponse buy = place(buyer(50_000_000), OrderSide.BUY, 100, 101_000);

        assertThat(buy.order().status()).isEqualTo(OrderStatus.PENDING);
        assertThat(tradeRepository.findByStock_IdOrderByIdAsc(stock.getId())).isEmpty();
    }

    @Test
    void ownCrossingOrder_rejected_nonCrossingAllowed() {
        User u = testData.newUser(50_000_000);
        testData.giveShares(u, stock.getSymbol(), 100);
        place(u, OrderSide.SELL, 100, 100_000);

        assertThatThrownBy(() -> place(u, OrderSide.BUY, 10, 100_000))     // sẽ khớp với lệnh bán của chính mình
            .isInstanceOf(SelfTradeException.class);
        assertThat(testData.balanceOf(u.getUsername())).isEqualTo(50_000_000);   // bị chặn → không trừ tiền

        PlaceOrderResponse lower = place(u, OrderSide.BUY, 10, 99_000);    // thấp hơn giá bán của mình → hợp lệ
        assertThat(lower.order().status()).isEqualTo(OrderStatus.PENDING);
    }

    @Test
    void cancelBuyAfterPartialMatch_refundsOnlyUnmatchedPart() {
        place(seller(30), OrderSide.SELL, 30, 100_000);                    // chỉ có 30 cổ phiếu để bán
        User chi = buyer(50_000_000);
        PlaceOrderResponse buy = place(chi, OrderSide.BUY, 100, 100_000);  // giữ 10 triệu, khớp được 30
        assertThat(buy.order().status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);

        orderService.cancelOrder(chi.getUsername(), buy.order().id());

        // 3 triệu đã trả cho 30 cổ phiếu; chỉ 70 × 100.000 = 7 triệu được hoàn
        assertThat(testData.balanceOf(chi.getUsername())).isEqualTo(47_000_000);
        assertThat(sharesOf(chi)).isEqualTo(30);
    }

    // ---- helpers ----

    private User buyer(long money) {
        return testData.newUser(money);
    }

    private User seller(int shares) {
        User u = testData.newUser(0);
        testData.giveShares(u, stock.getSymbol(), shares);
        return u;
    }

    private PlaceOrderResponse place(User u, OrderSide side, int qty, long price) {
        return placement.place(u.getUsername(), UUID.randomUUID().toString(),
            new PlaceOrderRequest(stock.getSymbol(), side, qty, price));
    }

    private int sharesOf(User u) {
        return holdingRepository.findByUser_UsernameOrderByStock_SymbolAsc(u.getUsername()).stream()
            .filter(h -> h.getStock().getId().equals(stock.getId()))
            .mapToInt(h -> h.getQuantity()).sum();
    }
}
