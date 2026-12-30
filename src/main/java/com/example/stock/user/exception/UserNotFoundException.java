package com.example.stock.user.exception;

public class UserNotFoundException extends RuntimeException {

    public UserNotFoundException(String username) {
        super("Không tìm thấy người dùng " + username);
    }
}
