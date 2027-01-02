package com.example.stock.orderbook;

import com.example.stock.order.PriceLevel;

import java.util.List;

/**
 * Ảnh chụp bảng giá của một mã (Tuần 6, Ngày 7):
 *   lastPrice = giá khớp gần nhất; bids = các mức giá mua tốt nhất; asks = các mức giá bán tốt nhất.
 * Không có tên ai đặt lệnh — bảng giá là thông tin công khai.
 */
public record OrderBookSnapshot(String symbol, long lastPrice, List<PriceLevel> bids, List<PriceLevel> asks) {
}
