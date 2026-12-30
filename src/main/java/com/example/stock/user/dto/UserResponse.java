package com.example.stock.user.dto;

import com.example.stock.user.User;

public record UserResponse(String username, long balance) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getUsername(), user.getBalance());
    }
}
