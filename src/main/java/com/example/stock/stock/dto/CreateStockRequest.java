package com.example.stock.stock.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public record CreateStockRequest(
    @NotNull(message = "Mã không được để trống")
    @Pattern(regexp = "[A-Z0-9]{3}", message = "Mã gồm 3 chữ in hoa hoặc số")
    String symbol,

    @Positive(message = "Giá phải lớn hơn 0")
    long price
) {}
