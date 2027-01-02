package com.example.stock.orderbook;

/** Sự kiện "sổ lệnh của mã này vừa thay đổi" (có lệnh mới, lệnh bị hủy, hoặc vừa khớp). */
public record OrderBookChanged(String symbol) {
}
