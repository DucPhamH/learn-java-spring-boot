package com.example.stock;

public class InsufficientBalanceException extends RuntimeException {

    public InsufficientBalanceException(long balance, long required) {
        super("Số dư không đủ: cần " + required + " nhưng chỉ có " + balance);
    }
}
