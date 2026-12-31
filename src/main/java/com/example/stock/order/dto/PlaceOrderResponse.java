package com.example.stock.order.dto;

/**
 * Trả về lệnh + số dư ví sau khi xử lý.
 * replayed = true: đây là lệnh ĐÃ TẠO TRƯỚC ĐÓ với cùng Idempotency-Key (request gửi lặp),
 *                  không có lệnh mới nào được tạo.
 */
public record PlaceOrderResponse(OrderResponse order, long balanceAfter, boolean replayed) {}
