package com.example.stock;

public record UserResponse(String username, long balance) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getUsername(), user.getBalance());
    }
}
