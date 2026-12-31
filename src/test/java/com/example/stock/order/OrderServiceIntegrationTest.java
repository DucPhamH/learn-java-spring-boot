package com.example.stock.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.stock.holding.HoldingRepository;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.exception.IdempotencyKeyReusedException;
import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** Các nhánh của OrderService mà báo cáo JaCoCo chỉ ra là chưa có test (Tuần 5, Ngày 6). */
@SpringBootTest
@Import(TestcontainersConfig.class)   // DB riêng cho test (Testcontainers), không dùng DB dev
class OrderServiceIntegrationTest {

    @Autowired OrderService orderService;
    @Autowired HoldingRepository holdingRepository;
    @Autowired TestData testData;

    @Test
    void cancelBuyOrder_refundsMoney() {
        User u = testData.newUser(50_000_000);
        var placed = orderService.placeOrder(u.getUsername(), "k1", new PlaceOrderRequest("FPT", OrderSide.BUY, 100, 100_000));
        assertThat(testData.balanceOf(u.getUsername())).isEqualTo(40_000_000);

        var cancelled = orderService.cancelOrder(u.getUsername(), placed.order().id());

        assertThat(cancelled.order().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(testData.balanceOf(u.getUsername())).isEqualTo(50_000_000);        // hoàn đủ 10 triệu
    }

    @Test
    void cancelSellOrder_releasesShares() {
        User u = testData.newUser(0);
        testData.giveShares(u, "FPT", 100);
        var placed = orderService.placeOrder(u.getUsername(), "k1", new PlaceOrderRequest("FPT", OrderSide.SELL, 30, 105_000));
        assertThat(fptOf(u)).isEqualTo(70);

        orderService.cancelOrder(u.getUsername(), placed.order().id());

        assertThat(fptOf(u)).isEqualTo(100);                                           // trả lại đủ 30 cổ phiếu
    }

    @Test
    void sameKeyDifferentPayload_throws422Exception() {
        User u = testData.newUser(50_000_000);
        orderService.placeOrder(u.getUsername(), "k1", new PlaceOrderRequest("FPT", OrderSide.BUY, 1, 100_000));

        assertThatThrownBy(() -> orderService.placeOrder(u.getUsername(), "k1",
                new PlaceOrderRequest("FPT", OrderSide.BUY, 2, 100_000)))               // cùng key, khác khối lượng
            .isInstanceOf(IdempotencyKeyReusedException.class);
        assertThat(testData.balanceOf(u.getUsername())).isEqualTo(49_900_000);         // chỉ trừ tiền lệnh đầu
    }

    private int fptOf(User u) {
        return holdingRepository.findByUser_UsernameOrderByStock_SymbolAsc(u.getUsername()).getFirst().getQuantity();
    }
}
