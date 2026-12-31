package com.example.stock.order.dto;

import com.example.stock.order.Order;
import com.example.stock.order.OrderSide;
import com.example.stock.order.OrderStatus;

import java.time.Instant;

public record OrderResponse(
    Long id,
    String symbol,
    OrderSide side,
    int quantity,
    long price,
    int filledQuantity,     // đã khớp bao nhiêu (Tuần 6)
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
            order.getFilledQuantity(),
            order.getStatus(),
            order.getCreatedAt());
    }
}
