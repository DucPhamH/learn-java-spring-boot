package com.example.stock.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
    @NotBlank(message = "Tên đăng nhập không được để trống")
    @Size(min = 3, max = 50, message = "Tên đăng nhập từ 3 đến 50 ký tự")
    @Pattern(regexp = "[a-z0-9_]+", message = "Tên đăng nhập chỉ gồm chữ thường, số và dấu _")
    String username,

    // BCrypt chỉ đọc 72 byte đầu của mật khẩu → giới hạn 72
    @NotBlank(message = "Mật khẩu không được để trống")
    @Size(min = 8, max = 72, message = "Mật khẩu từ 8 đến 72 ký tự")
    String password
) {}
