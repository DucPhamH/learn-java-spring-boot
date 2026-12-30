package com.example.stock;

// Dữ liệu trả về cho client: chỉ những gì client cần thấy, tách khỏi entity
public record StockResponse(String symbol, long price) {

    public static StockResponse from(Stock stock) {
        return new StockResponse(stock.getSymbol(), stock.getPrice());
    }
}
