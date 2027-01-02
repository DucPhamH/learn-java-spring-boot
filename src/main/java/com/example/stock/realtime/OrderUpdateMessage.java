package com.example.stock.realtime;

import com.example.stock.matching.TradeExecuted;
import com.example.stock.order.OrderSide;
import com.example.stock.order.OrderStatus;

import java.time.Instant;

/**
 * Tin gửi vào kênh RIÊNG /user/queue/orders (Tuần 6, Ngày 6): "lệnh CỦA BẠN vừa khớp".
 * Chỉ chủ lệnh nhận được.
 */
public record OrderUpdateMessage(
    Long orderId,
    String symbol,
    OrderSide side,
    long tradePrice,         // giá của lần khớp này
    int tradeQuantity,       // khớp bao nhiêu trong lần này
    int filledQuantity,      // tổng đã khớp của lệnh
    int quantity,            // tổng khối lượng đặt
    OrderStatus status,      // PARTIALLY_FILLED / FILLED
    Instant executedAt
) {

    public static OrderUpdateMessage of(TradeExecuted e, TradeExecuted.OrderFill order) {
        return new OrderUpdateMessage(order.orderId(), e.symbol(), order.side(), e.price(), e.quantity(),
            order.filledQuantity(), order.quantity(), order.status(), e.executedAt());
    }
}
