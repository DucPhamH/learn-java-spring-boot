package com.example.stock.support;

import com.example.stock.holding.Holding;
import com.example.stock.holding.HoldingRepository;
import com.example.stock.stock.Stock;
import com.example.stock.stock.StockRepository;
import com.example.stock.user.Role;
import com.example.stock.user.User;
import com.example.stock.user.UserRepository;

import java.util.UUID;

/**
 * Tạo dữ liệu RIÊNG cho từng test.
 * Mỗi test có user của riêng nó (tên ngẫu nhiên) → các test không giẫm lên dữ liệu của nhau,
 * không cần reset số dư của an / binh trước mỗi test, và chạy theo thứ tự nào cũng đúng.
 */
public class TestData {

    // BCrypt của "matkhau123" (tạo sẵn bằng pgcrypto) → không cần PasswordEncoder, dùng được cả trong @DataJpaTest
    public static final String PASSWORD = "matkhau123";
    private static final String PASSWORD_HASH = "$2a$10$ouFriuzAyZFrXXcBy2I1v.G7kZiVjkDcnbExMEYJBg32ClyyfH6je";

    private final UserRepository users;
    private final StockRepository stocks;
    private final HoldingRepository holdings;

    public TestData(UserRepository users, StockRepository stocks, HoldingRepository holdings) {
        this.users = users;
        this.stocks = stocks;
        this.holdings = holdings;
    }

    /** User mới, tên ngẫu nhiên (vd "u_3f9a1c2b"), có số dư cho trước. */
    public User newUser(long balance) {
        String name = "u_" + UUID.randomUUID().toString().substring(0, 8);
        return users.save(new User(name, balance, PASSWORD_HASH, Role.USER));
    }

    /**
     * Mã cổ phiếu mới, tên ngẫu nhiên (vd "T3F9A1C2"). Test khớp lệnh PHẢI dùng mã riêng:
     * nếu dùng chung FPT, lệnh của test này sẽ khớp nhầm với lệnh còn sót lại của test khác.
     */
    public Stock newStock(long price) {
        String symbol = "T" + UUID.randomUUID().toString().replace("-", "").substring(0, 7).toUpperCase();
        return stocks.save(new Stock(symbol, price));
    }

    /** Cho user sở hữu sẵn một số cổ phiếu (để test lệnh bán). */
    public void giveShares(User user, String symbol, int quantity) {
        var stock = stocks.findBySymbol(symbol).orElseThrow();
        holdings.save(new Holding(user, stock, quantity));
    }

    public long balanceOf(String username) {
        return users.findByUsername(username).orElseThrow().getBalance();
    }
}
