package com.example.stock.order;

/** Một mức giá trong sổ lệnh: giá và TỔNG khối lượng còn chờ ở giá đó (gộp mọi lệnh cùng giá). */
public record PriceLevel(long price, long quantity) {
}
