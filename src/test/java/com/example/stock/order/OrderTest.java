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

    // ===== Tuần 6, Ngày 1: khớp từng phần =====

    @Test
    void fill_part_becomesPartiallyFilled() {
        Order order = buy(100, 100_000);

        order.fill(30);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(order.getFilledQuantity()).isEqualTo(30);
        assertThat(order.remaining()).isEqualTo(70);
        assertThat(order.remainingAmount()).isEqualTo(7_000_000);   // 70 × 100.000 — tiền còn bị giữ
    }

    @Test
    void fill_rest_becomesFilled() {
        Order order = buy(100, 100_000);
        order.fill(30);

        order.fill(70);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.remaining()).isZero();
    }

    @Test
    void fill_moreThanRemaining_throwsAndChangesNothing() {
        Order order = buy(100, 100_000);
        order.fill(30);

        assertThatThrownBy(() -> order.fill(71)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> order.fill(0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(order.getFilledQuantity()).isEqualTo(30);                 // không đổi gì
    }

    @Test
    void fill_cancelledOrFilledOrder_throws() {
        Order cancelled = buy(100, 100_000);
        cancelled.cancel();
        Order filled = buy(100, 100_000);
        filled.fill(100);

        assertThatThrownBy(() -> cancelled.fill(1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> filled.fill(1)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cancel_partiallyFilled_allowed_filledNot() {
        Order partial = buy(100, 100_000);
        partial.fill(30);
        Order filled = buy(100, 100_000);
        filled.fill(100);

        partial.cancel();

        assertThat(partial.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(partial.getFilledQuantity()).isEqualTo(30);              // phần đã khớp vẫn ghi nhận
        assertThatThrownBy(filled::cancel).isInstanceOf(OrderNotCancellableException.class);
    }
}
