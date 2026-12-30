package com.example.stock.order.exception;

public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(Long id) {
        super("Không tìm thấy lệnh " + id);
    }
}
