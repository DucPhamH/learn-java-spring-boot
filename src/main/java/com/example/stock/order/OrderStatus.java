package com.example.stock.order;

public enum OrderStatus {
    PENDING,            // đang chờ khớp, chưa khớp cổ phiếu nào
    PARTIALLY_FILLED,   // đã khớp một phần, phần còn lại vẫn chờ
    FILLED,             // đã khớp hết
    CANCELLED;          // đã hủy (phần chưa khớp được hoàn lại)

    /** Lệnh còn nằm trong sổ lệnh, còn khớp tiếp hoặc hủy được. */
    public boolean isOpen() {
        return this == PENDING || this == PARTIALLY_FILLED;
    }
}
