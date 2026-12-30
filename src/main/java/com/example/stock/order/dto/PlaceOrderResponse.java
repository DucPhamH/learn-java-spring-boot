package com.example.stock.order.dto;

// Trả về lệnh vừa tạo + số dư ví sau khi trừ tiền
public record PlaceOrderResponse(OrderResponse order, long balanceAfter) {}
