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

    // Đã khớp bao nhiêu cổ phiếu (0 → quantity). Còn lại = quantity - filledQuantity
    @Column(name = "filled_quantity", nullable = false)
    private int filledQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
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

    /** Số cổ phiếu chưa khớp. */
    public int remaining() {
        return quantity - filledQuantity;
    }

    /** Tiền đang bị giữ cho phần chưa khớp của lệnh MUA (theo giá đặt) = tiền hoàn lại nếu hủy. */
    public long remainingAmount() {
        return Math.multiplyExact((long) remaining(), price);
    }

    /** Khớp thêm qty cổ phiếu. Đủ khối lượng → FILLED, chưa đủ → PARTIALLY_FILLED. */
    public void fill(int qty) {
        if (!status.isOpen()) {
            throw new IllegalStateException("Lệnh " + id + " đang " + status + ", không khớp được");
        }
        if (qty <= 0 || qty > remaining()) {
            throw new IllegalArgumentException("Khớp " + qty + " vượt khối lượng còn lại " + remaining());
        }
        filledQuantity += qty;
        status = remaining() == 0 ? OrderStatus.FILLED : OrderStatus.PARTIALLY_FILLED;
    }

    // Hủy được lệnh còn trong sổ (chờ khớp hoặc đã khớp một phần); phần đã khớp giữ nguyên
    public void cancel() {
        if (!status.isOpen()) {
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

    public int getFilledQuantity() {
        return filledQuantity;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
