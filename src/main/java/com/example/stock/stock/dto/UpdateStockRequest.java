package com.example.stock.stock.dto;

import jakarta.validation.constraints.Positive;

public record UpdateStockRequest(
    @Positive(message = "Giá phải lớn hơn 0")
    long price
) {}
