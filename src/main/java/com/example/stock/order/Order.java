package com.example.stock.order;

import com.example.stock.stock.Stock;
import com.example.stock.order.exception.OrderNotCancellableException;
import com.example.stock.user.User;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Nhiều lệnh thuộc về MỘT user. Cột khóa ngoại trong bảng orders là user_id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    // Nhiều lệnh cùng đặt cho MỘT mã cổ phiếu. Cột khóa ngoại là stock_id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id")
    private Stock stock;

    // Lưu enum xuống DB dưới dạng chữ "BUY"/"SELL" (không phải số 0/1)
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 4)
    private OrderSide side;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private long price;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OrderStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // Mã client gửi kèm (header Idempotency-Key) để gửi lại không tạo lệnh trùng
    @Column(name = "idempotency_key", length = 64, updatable = false)
    private String idempotencyKey;

    protected Order() {
    }

    public Order(User user, Stock stock, OrderSide side, int quantity, long price, String idempotencyKey) {
        this.user = user;
        this.stock = stock;
        this.side = side;
        this.quantity = quantity;
        this.price = price;
        this.status = OrderStatus.PENDING;
        this.createdAt = Instant.now();
        this.idempotencyKey = idempotencyKey;
    }

    /** Request gửi lại có cùng nội dung với lệnh đã tạo không? (cùng key mà khác nội dung = lỗi client) */
    public boolean sameRequestAs(String symbol, OrderSide side, int quantity, long price) {
        return this.stock.getSymbol().equalsIgnoreCase(symbol)
            && this.side == side
            && this.quantity == quantity
            && this.price == price;
    }

    // Tổng tiền của lệnh = khối lượng × giá. multiplyExact ném lỗi nếu tràn số
    public long totalAmount() {
        return Math.multiplyExact((long) quantity, price);
    }

    // Chỉ hủy được lệnh đang chờ khớp
    public void cancel() {
        if (status != OrderStatus.PENDING) {
            throw new OrderNotCancellableException(id, status);
        }
        this.status = OrderStatus.CANCELLED;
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

    public OrderSide getSide() {
        return side;
    }

    public int getQuantity() {
        return quantity;
    }

    public long getPrice() {
        return price;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
