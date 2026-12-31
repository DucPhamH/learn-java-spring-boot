package com.example.stock.matching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.stock.holding.HoldingRepository;
import com.example.stock.order.BookEntry;
import com.example.stock.order.OrderRepository;
import com.example.stock.order.OrderService;
import com.example.stock.order.OrderSide;
import com.example.stock.order.OrderStatus;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.stock.Stock;
import com.example.stock.stock.StockRepository;
import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.trade.TradeRepository;
import com.example.stock.user.User;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Tuần 6, Ngày 2: gọi settle() BẰNG TAY với một cặp lệnh, kiểm tra tiền + cổ phiếu của hai người
 * đúng đến từng đồng. (Ngày 3 bộ khớp mới tự tìm cặp lệnh.)
 * Lệnh được đặt qua OrderService.placeOrder (không qua bộ khớp) → còn PENDING để ta tự settle.
 */
@SpringBootTest
@Import(TestcontainersConfig.class)
class SettlementServiceTest {

    @Autowired SettlementService settlement;
    @Autowired OrderService orderService;
    @Autowired OrderRepository orderRepository;
    @Autowired HoldingRepository holdingRepository;
    @Autowired StockRepository stockRepository;
    @Autowired TradeRepository tradeRepository;
    @Autowired TestData testData;

    Stock stock;          // mã riêng của từng test
    User buyer;           // 50 triệu
    User seller;          // 0 đồng, 100 cổ phiếu

    @BeforeEach
    void setUp() {
        stock = testData.newStock(100_000);
        buyer = testData.newUser(50_000_000);
        seller = testData.newUser(0);
        testData.giveShares(seller, stock.getSymbol(), 100);
    }

    @Test
    void samePriceSameQuantity_bothFilled_moneyAndSharesMove() {
        BookEntry sell = place(seller, OrderSide.SELL, 100, 100_000);
        BookEntry buy = place(buyer, OrderSide.BUY, 100, 100_000);       // bị giữ 10 triệu → còn 40 triệu

        var trade = settlement.settle(buy, sell).orElseThrow();

        assertThat(trade.getQuantity()).isEqualTo(100);
        assertThat(trade.getPrice()).isEqualTo(100_000);
        assertThat(statusOf(buy)).isEqualTo(OrderStatus.FILLED);
        assertThat(statusOf(sell)).isEqualTo(OrderStatus.FILLED);
        assertThat(testData.balanceOf(buyer.getUsername())).isEqualTo(40_000_000);   // 10 triệu đã sang người bán
        assertThat(testData.balanceOf(seller.getUsername())).isEqualTo(10_000_000);
        assertThat(sharesOf(buyer)).isEqualTo(100);                                  // dòng danh mục được TẠO mới
        assertThat(sharesOf(seller)).isZero();                                       // 100 đã bị giữ lúc đặt bán
    }

    @Test
    void buyerBidHigher_sellerWasFirst_tradesAtSellPrice_buyerGetsRefund() {
        BookEntry sell = place(seller, OrderSide.SELL, 100, 102_000);    // nằm sẵn trong sổ
        BookEntry buy = place(buyer, OrderSide.BUY, 100, 102_500);       // giữ 10.250.000

        var trade = settlement.settle(buy, sell).orElseThrow();

        assertThat(trade.getPrice()).isEqualTo(102_000);                  // giá của lệnh đến trước
        assertThat(testData.balanceOf(seller.getUsername())).isEqualTo(10_200_000);
        assertThat(testData.balanceOf(buyer.getUsername()))
            .isEqualTo(50_000_000 - 10_250_000 + 50_000);                 // hoàn (102.500 − 102.000) × 100
        assertThat(stockRepository.findById(stock.getId()).orElseThrow().getPrice()).isEqualTo(102_000);
    }

    @Test
    void buyerWasFirst_sellerAsksLower_tradesAtBuyPrice_noRefund() {
        BookEntry buy = place(buyer, OrderSide.BUY, 100, 102_500);       // nằm sẵn trong sổ
        BookEntry sell = place(seller, OrderSide.SELL, 100, 102_000);    // đến sau, chịu bán rẻ hơn

        var trade = settlement.settle(buy, sell).orElseThrow();

        assertThat(trade.getPrice()).isEqualTo(102_500);                  // người bán được lợi giá tốt hơn mình đặt
        assertThat(testData.balanceOf(seller.getUsername())).isEqualTo(10_250_000);
        assertThat(testData.balanceOf(buyer.getUsername())).isEqualTo(50_000_000 - 10_250_000);
    }

    @Test
    void smallerBuy_partiallyFillsSell() {
        BookEntry sell = place(seller, OrderSide.SELL, 100, 100_000);
        BookEntry buy = place(buyer, OrderSide.BUY, 30, 100_000);

        settlement.settle(buy, sell).orElseThrow();

        assertThat(statusOf(buy)).isEqualTo(OrderStatus.FILLED);
        var sellOrder = orderRepository.findById(sell.orderId()).orElseThrow();
        assertThat(sellOrder.getStatus()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(sellOrder.remaining()).isEqualTo(70);
        assertThat(sharesOf(buyer)).isEqualTo(30);
        assertThat(testData.balanceOf(seller.getUsername())).isEqualTo(3_000_000);
    }

    @Test
    void totalMoneyAndShares_neverChange() {
        long moneyBefore = 50_000_000 + 0;
        BookEntry sell = place(seller, OrderSide.SELL, 100, 101_000);
        BookEntry buy = place(buyer, OrderSide.BUY, 60, 103_000);

        settlement.settle(buy, sell).orElseThrow();

        // Tiền: số dư hai người + tiền còn bị giữ trong lệnh MUA chưa khớp (ở đây đã khớp hết → 0)
        long held = orderRepository.findById(buy.orderId()).orElseThrow().remainingAmount();
        assertThat(testData.balanceOf(buyer.getUsername()) + testData.balanceOf(seller.getUsername()) + held)
            .isEqualTo(moneyBefore);
        // Cổ phiếu: danh mục hai người + cổ phiếu còn bị giữ trong lệnh BÁN chưa khớp
        int heldShares = orderRepository.findById(sell.orderId()).orElseThrow().remaining();
        assertThat(sharesOf(buyer) + sharesOf(seller) + heldShares).isEqualTo(100);
    }

    @Test
    void orderCancelledBeforeSettle_nothingHappens() {
        BookEntry sell = place(seller, OrderSide.SELL, 100, 100_000);
        BookEntry buy = place(buyer, OrderSide.BUY, 100, 100_000);
        orderService.cancelOrder(seller.getUsername(), sell.orderId());          // hủy chen ngang

        assertThat(settlement.settle(buy, sell)).isEmpty();
        assertThat(testData.balanceOf(buyer.getUsername())).isEqualTo(40_000_000);   // vẫn chỉ bị giữ, chưa mất
        assertThat(tradeRepository.findByStock_IdOrderByIdAsc(stock.getId())).isEmpty();
    }

    @Test
    void sameUserOnBothSides_refused() {
        testData.giveShares(buyer, stock.getSymbol(), 10);
        BookEntry sell = place(buyer, OrderSide.SELL, 10, 100_000);
        BookEntry buy = place(buyer, OrderSide.BUY, 10, 99_000);   // không chéo giá → được đặt (chéo giá bị chặn từ Ngày 3)

        // Lớp chặn thứ hai: dù ai đó gọi settle với hai lệnh của cùng một người, settle vẫn từ chối
        assertThatThrownBy(() -> settlement.settle(buy, sell)).isInstanceOf(IllegalStateException.class);
    }

    // ---- helpers ----

    private BookEntry place(User u, OrderSide side, int qty, long price) {
        var res = orderService.placeOrder(u.getUsername(), UUID.randomUUID().toString(),
            new PlaceOrderRequest(stock.getSymbol(), side, qty, price));
        return new BookEntry(res.order().id(), u.getId(), price);
    }

    private OrderStatus statusOf(BookEntry e) {
        return orderRepository.findById(e.orderId()).orElseThrow().getStatus();
    }

    private int sharesOf(User u) {
        return holdingRepository.findByUser_UsernameOrderByStock_SymbolAsc(u.getUsername()).stream()
            .filter(h -> h.getStock().getId().equals(stock.getId()))
            .mapToInt(h -> h.getQuantity()).sum();
    }
}
