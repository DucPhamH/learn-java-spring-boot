package com.example.stock;

import java.time.Instant;

public record OrderResponse(
    Long id,
    String symbol,
    OrderSide side,
    int quantity,
    long price,
    OrderStatus status,
    Instant createdAt
) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(
            order.getId(),
            order.getStock().getSymbol(),   // ← đi sang bảng stocks (lazy loading)
            order.getSide(),
            order.getQuantity(),
            order.getPrice(),
            order.getStatus(),
            order.getCreatedAt());
    }
}
