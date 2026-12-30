package com.example.stock;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stocks")
public class StockController {

    private final StockService service;

    public StockController(StockService service) {
        this.service = service;
    }

    @GetMapping
    public List<StockResponse> findAll() {
        return service.findAll();
    }

    @GetMapping("/{symbol}")
    public StockResponse findOne(@PathVariable String symbol) {
        return service.findBySymbol(symbol);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StockResponse create(@Valid @RequestBody CreateStockRequest req) {
        return service.create(req.symbol(), req.price());
    }

    @PutMapping("/{symbol}")
    public StockResponse update(@PathVariable String symbol,
                        @Valid @RequestBody UpdateStockRequest req) {
        return service.updatePrice(symbol, req.price());
    }

    @DeleteMapping("/{symbol}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String symbol) {
        service.delete(symbol);
    }
}
