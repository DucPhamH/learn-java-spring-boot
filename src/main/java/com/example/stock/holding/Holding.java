package com.example.stock.holding;

import com.example.stock.holding.exception.InsufficientSharesException;
import com.example.stock.stock.Stock;
import com.example.stock.user.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Một dòng danh mục: user này đang có bao nhiêu cổ phiếu của mã này. */
@Entity
@Table(name = "holdings")
public class Holding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id")
    private Stock stock;

    // Số cổ phiếu CÓ THỂ BÁN (đã trừ phần đang treo trong các lệnh bán chưa khớp)
    @Column(nullable = false)
    private int quantity;

    @Version
    private long version;

    protected Holding() {
    }

    // Tạo dòng danh mục mới (dùng trong test; tuần 6: khi lệnh MUA khớp xong lần đầu với một mã)
    public Holding(User user, Stock stock, int quantity) {
        this.user = user;
        this.stock = stock;
        this.quantity = quantity;
    }

    /** Giữ lại cổ phiếu cho một lệnh bán. Không đủ thì ném lỗi, số lượng giữ nguyên. */
    public void reserve(int qty) {
        if (qty > quantity) {
            throw new InsufficientSharesException(stock.getSymbol(), quantity, qty);
        }
        this.quantity -= qty;
    }

    /** Nhận thêm cổ phiếu khi lệnh MUA khớp. */
    public void add(int qty) {
        this.quantity += qty;
    }

    /** Trả lại cổ phiếu khi lệnh bán bị hủy. */
    public void release(int qty) {
        this.quantity += qty;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Stock getStock() {
        return stock;
    }

    public int getQuantity() {
        return quantity;
    }
}
