package com.example.stock.stock;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "stocks")
public class Stock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 10)
    private String symbol;

    @Column(nullable = false)
    private long price;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // JPA bắt buộc có constructor không tham số (để Hibernate tự tạo object khi đọc DB)
    protected Stock() {
    }

    public Stock(String symbol, long price) {
        this.symbol = symbol;
        this.price = price;
        this.createdAt = Instant.now();
    }

    public void changePrice(long newPrice) {
        this.price = newPrice;
    }

    public Long getId() {
        return id;
    }

    public String getSymbol() {
        return symbol;
    }

    public long getPrice() {
        return price;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
