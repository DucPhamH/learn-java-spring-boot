package com.example.stock.matching;

import java.time.Instant;

/**
 * SỰ KIỆN "vừa khớp một lệnh" (Tuần 6, Ngày 5).
 * SettlementService phát ra sự kiện này; ai quan tâm (gửi WebSocket, gửi email...) thì tự lắng nghe.
 * Nhờ vậy SettlementService không cần biết gì về WebSocket.
 */
public record TradeExecuted(
    Long tradeId,
    String symbol,
    long price,
    int quantity,
    Long buyOrderId,
    Long sellOrderId,
    String buyer,
    String seller,
    Instant executedAt
) {
}
