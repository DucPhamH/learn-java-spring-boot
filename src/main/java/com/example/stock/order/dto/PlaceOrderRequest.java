package com.example.stock.order.dto;

import com.example.stock.order.OrderSide;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PlaceOrderRequest(
    @NotBlank(message = "Mã không được để trống")
    String symbol,

    @NotNull(message = "Phải chọn MUA (BUY) hoặc BÁN (SELL)")
    OrderSide side,

    @Positive(message = "Khối lượng phải lớn hơn 0")
    @Max(value = 1_000_000, message = "Khối lượng tối đa 1.000.000")
    int quantity,

    @Positive(message = "Giá phải lớn hơn 0")
    long price
) {}
