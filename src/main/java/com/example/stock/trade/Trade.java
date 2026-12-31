package com.example.stock.trade;

import com.example.stock.order.Order;
import com.example.stock.stock.Stock;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Một lần khớp = biên lai: lệnh mua nào, lệnh bán nào, giá nào, bao nhiêu cổ phiếu, lúc nào. Không bao giờ sửa. */
@Entity
@Table(name = "trades")
public class Trade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id", updatable = false)
    private Stock stock;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "buy_order_id", updatable = false)
    private Order buyOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sell_order_id", updatable = false)
    private Order sellOrder;

    @Column(nullable = false, updatable = false)
    private long price;

    @Column(nullable = false, updatable = false)
    private int quantity;

    @Column(name = "executed_at", nullable = false, updatable = false)
    private Instant executedAt;

    protected Trade() {
    }

    public Trade(Stock stock, Order buyOrder, Order sellOrder, long price, int quantity) {
        this.stock = stock;
        this.buyOrder = buyOrder;
        this.sellOrder = sellOrder;
        this.price = price;
        this.quantity = quantity;
        this.executedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Stock getStock() { return stock; }
    public Order getBuyOrder() { return buyOrder; }
    public Order getSellOrder() { return sellOrder; }
    public long getPrice() { return price; }
    public int getQuantity() { return quantity; }
    public Instant getExecutedAt() { return executedAt; }
}
