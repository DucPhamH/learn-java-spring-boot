package com.example.stock.holding.exception;

public class InsufficientSharesException extends RuntimeException {

    public InsufficientSharesException(String symbol, int available, int required) {
        super("Không đủ cổ phiếu " + symbol + ": muốn bán " + required + " nhưng chỉ có " + available);
    }
}
