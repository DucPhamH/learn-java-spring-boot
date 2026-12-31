package com.example.stock.holding.dto;

import com.example.stock.holding.Holding;

public record HoldingResponse(String symbol, int quantity) {

    public static HoldingResponse from(Holding holding) {
        return new HoldingResponse(holding.getStock().getSymbol(), holding.getQuantity());
    }
}
