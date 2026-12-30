package com.example.stock.stock.exception;

public class StockNotFoundException extends RuntimeException {

    public StockNotFoundException(String symbol) {
        super("Không tìm thấy mã " + symbol);
    }
}
