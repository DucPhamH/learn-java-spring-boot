package com.example.stock.realtime;

import com.example.stock.matching.TradeExecuted;

import java.time.Instant;

/**
 * Tin gửi vào kênh CHUNG /topic/trades/{mã}: ai đang xem mã đó cũng nhận được.
 * Cố ý KHÔNG có tên người mua / người bán: bảng giá công khai không được lộ ai đang giao dịch.
 */
public record TradeMessage(Long tradeId, String symbol, long price, int quantity, Instant executedAt) {

    public static TradeMessage from(TradeExecuted e) {
        return new TradeMessage(e.tradeId(), e.symbol(), e.price(), e.quantity(), e.executedAt());
    }
}
