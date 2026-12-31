package com.example.stock.order.exception;

public class SelfTradeException extends RuntimeException {

    public SelfTradeException(String symbol) {
        super("Bạn đang có lệnh " + symbol + " ở phía ngược lại sẽ tự khớp với lệnh này. Hãy hủy lệnh đó hoặc đổi giá.");
    }
}
