package com.example.stock.order.exception;

public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException(String key) {
        super("Idempotency-Key '" + key + "' đã được dùng cho một lệnh khác nội dung");
    }
}
