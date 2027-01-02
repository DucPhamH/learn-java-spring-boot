package com.example.stock.matching;

import com.example.stock.order.OrderSide;
import com.example.stock.order.OrderStatus;

import java.time.Instant;

/**
 * SỰ KIỆN "vừa khớp một lệnh" (Tuần 6, Ngày 5–6).
 * SettlementService phát ra sự kiện này; ai quan tâm (gửi WebSocket, gửi email...) thì tự lắng nghe.
 * Nhờ vậy SettlementService không cần biết gì về WebSocket.
 */
public record TradeExecuted(
    Long tradeId,
    String symbol,
    long price,          // giá khớp
    int quantity,        // khối lượng khớp lần này
    OrderFill buy,       // lệnh mua SAU lần khớp này
    OrderFill sell,      // lệnh bán SAU lần khớp này
    Instant executedAt
) {

    /** Tình trạng một lệnh ngay sau lần khớp: của ai, khớp được bao nhiêu / tổng bao nhiêu, trạng thái gì. */
    public record OrderFill(Long orderId, String username, OrderSide side,
                            int quantity, int filledQuantity, OrderStatus status) {
    }
}
