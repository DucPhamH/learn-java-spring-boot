package com.example.stock.order;

/**
 * Một dòng trong sổ lệnh, chỉ những gì bộ khớp cần để quyết định và để khóa đúng thứ tự:
 * id lệnh, id chủ lệnh, giá. Đọc bằng projection (không phải entity) → luôn là dữ liệu mới nhất trong DB.
 */
public record BookEntry(Long orderId, Long userId, long price) {
}
