package com.example.stock.order;

import java.util.Set;

public enum OrderStatus {
    PENDING,            // đang chờ khớp, chưa khớp cổ phiếu nào
    PARTIALLY_FILLED,   // đã khớp một phần, phần còn lại vẫn chờ
    FILLED,             // đã khớp hết
    CANCELLED;          // đã hủy (phần chưa khớp được hoàn lại)

    /** Các trạng thái "còn mở" — dùng trong câu truy vấn sổ lệnh. */
    public static final Set<OrderStatus> OPEN = Set.of(PENDING, PARTIALLY_FILLED);

    /** Lệnh còn nằm trong sổ lệnh, còn khớp tiếp hoặc hủy được. */
    public boolean isOpen() {
        return this == PENDING || this == PARTIALLY_FILLED;
    }
}
