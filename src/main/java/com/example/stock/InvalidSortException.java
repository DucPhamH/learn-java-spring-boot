package com.example.stock;

public class InvalidSortException extends RuntimeException {

    public InvalidSortException(String property) {
        super("Không thể sắp xếp theo '" + property + "'");
    }
}
