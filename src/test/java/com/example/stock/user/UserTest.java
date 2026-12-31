package com.example.stock.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.stock.user.exception.InsufficientBalanceException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Unit test THUẦN: không Spring, không DB — chỉ new object rồi kiểm tra. Chạy trong vài mili giây. */
class UserTest {

    private static User userWithBalance(long balance) {
        return new User("binh", balance, "hash", Role.USER);
    }

    @Test
    void withdraw_enoughBalance_decreasesBalance() {
        User binh = userWithBalance(50_000_000);       // chuẩn bị (Arrange)

        binh.withdraw(10_000_000);                     // làm (Act)

        assertThat(binh.getBalance()).isEqualTo(40_000_000);   // kiểm tra (Assert)
    }

    @Test
    void withdraw_notEnough_throwsAndKeepsBalance() {
        User binh = userWithBalance(5_000_000);

        assertThatThrownBy(() -> binh.withdraw(10_000_000))
            .isInstanceOf(InsufficientBalanceException.class)
            .hasMessageContaining("Số dư không đủ");
        assertThat(binh.getBalance()).isEqualTo(5_000_000);    // lỗi rồi thì số dư không được đổi
    }

    // Nhiều trường hợp trong MỘT test. Dòng thứ 2 là GIÁ TRỊ BIÊN: rút đúng bằng số dư — chỗ dễ sai nhất
    @ParameterizedTest(name = "số dư {0}, rút {1} → còn {2}")
    @CsvSource({
        "50000000, 10000000, 40000000",
        "50000000, 50000000, 0",
        "1,        1,        0",
    })
    void withdraw_validAmounts(long balance, long amount, long expected) {
        User u = userWithBalance(balance);

        u.withdraw(amount);

        assertThat(u.getBalance()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "số dư {0}, rút {1} → lỗi")
    @CsvSource({
        "0,        1",
        "49999999, 50000000",       // thiếu đúng 1 đồng
    })
    void withdraw_tooMuch_throws(long balance, long amount) {
        assertThatThrownBy(() -> userWithBalance(balance).withdraw(amount))
            .isInstanceOf(InsufficientBalanceException.class);
    }

    @Test
    void deposit_increasesBalance() {
        User binh = userWithBalance(40_000_000);

        binh.deposit(10_000_000);

        assertThat(binh.getBalance()).isEqualTo(50_000_000);
    }
}
