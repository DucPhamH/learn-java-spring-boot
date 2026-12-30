package com.example.stock;

import jakarta.validation.constraints.Positive;

public record UpdateStockRequest(
    @Positive(message = "Giá phải lớn hơn 0")
    long price
) {}
