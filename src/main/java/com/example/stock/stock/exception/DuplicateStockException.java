package com.example.stock.stock.exception;

public class DuplicateStockException extends RuntimeException {

    public DuplicateStockException(String symbol) {
        super("Mã " + symbol + " đã tồn tại");
    }
}
