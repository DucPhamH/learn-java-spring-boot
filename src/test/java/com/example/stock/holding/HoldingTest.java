package com.example.stock.holding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.stock.holding.exception.InsufficientSharesException;
import com.example.stock.stock.Stock;
import com.example.stock.user.Role;
import com.example.stock.user.User;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class HoldingTest {

    private static Holding anHolds(int quantity) {
        return new Holding(new User("an", 0, "hash", Role.USER), new Stock("FPT", 100_000), quantity);
    }

    @ParameterizedTest(name = "có {0}, giữ lại {1} → còn {2}")
    @CsvSource({
        "100, 20,  80",
        "100, 100, 0",      // bán đúng bằng số đang có: giá trị biên
    })
    void reserve_enoughShares(int held, int reserve, int expected) {
        Holding h = anHolds(held);

        h.reserve(reserve);

        assertThat(h.getQuantity()).isEqualTo(expected);
    }

    @Test
    void reserve_notEnough_throwsAndKeepsQuantity() {
        Holding h = anHolds(100);

        assertThatThrownBy(() -> h.reserve(101))
            .isInstanceOf(InsufficientSharesException.class)
            .hasMessageContaining("FPT")
            .hasMessageContaining("101");
        assertThat(h.getQuantity()).isEqualTo(100);
    }

    @Test
    void release_returnsShares() {
        Holding h = anHolds(80);

        h.release(20);

        assertThat(h.getQuantity()).isEqualTo(100);
    }
}
