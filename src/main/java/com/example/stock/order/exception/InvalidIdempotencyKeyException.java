package com.example.stock.order.exception;

public class InvalidIdempotencyKeyException extends RuntimeException {

    public InvalidIdempotencyKeyException() {
        super("Idempotency-Key phải có từ 1 đến 64 ký tự");
    }
}
