package com.example.stock;

public class DuplicateStockException extends RuntimeException {

    public DuplicateStockException(String symbol) {
        super("Mã " + symbol + " đã tồn tại");
    }
}
