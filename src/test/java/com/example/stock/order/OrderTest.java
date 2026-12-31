package com.example.stock.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.stock.order.exception.OrderNotCancellableException;
import com.example.stock.stock.Stock;
import com.example.stock.user.Role;
import com.example.stock.user.User;

import org.junit.jupiter.api.Test;

class OrderTest {

    private static final User BINH = new User("binh", 50_000_000, "hash", Role.USER);
    private static final Stock FPT = new Stock("FPT", 100_000);

    private static Order buy(int quantity, long price) {
        return new Order(BINH, FPT, OrderSide.BUY, quantity, price, "key-1");
    }

    @Test
    void newOrder_isPending() {
        assertThat(buy(100, 100_000).getStatus()).isEqualTo(OrderStatus.PENDING);
    }

    @Test
    void totalAmount_isQuantityTimesPrice() {
        assertThat(buy(100, 100_000).totalAmount()).isEqualTo(10_000_000);
    }

    @Test
    void totalAmount_overflow_throwsInsteadOfNegativeNumber() {
        // Nếu nhân thường (quantity * price), số quá lớn sẽ tràn thành số ÂM → "trừ" ra tiền!
        // Math.multiplyExact ném lỗi thay vì âm thầm trả kết quả sai.
        Order huge = buy(3, Long.MAX_VALUE / 2);

        assertThatThrownBy(huge::totalAmount).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void cancel_pendingOrder_becomesCancelled() {
        Order order = buy(100, 100_000);

        order.cancel();

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void cancel_twice_throws() {
        Order order = buy(100, 100_000);
        order.cancel();

        assertThatThrownBy(order::cancel)
            .isInstanceOf(OrderNotCancellableException.class)
            .hasMessageContaining("CANCELLED");
    }

    @Test
    void sameRequestAs_comparesSymbolSideQuantityPrice() {
        Order order = buy(100, 100_000);

        assertThat(order.sameRequestAs("FPT", OrderSide.BUY, 100, 100_000)).isTrue();
        assertThat(order.sameRequestAs("fpt", OrderSide.BUY, 100, 100_000)).isTrue();    // không phân biệt hoa thường
        assertThat(order.sameRequestAs("FPT", OrderSide.BUY, 200, 100_000)).isFalse();   // khác khối lượng
        assertThat(order.sameRequestAs("FPT", OrderSide.SELL, 100, 100_000)).isFalse();  // khác chiều
        assertThat(order.sameRequestAs("VNM", OrderSide.BUY, 100, 100_000)).isFalse();   // khác mã
    }
}
