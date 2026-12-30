package com.example.stock.stock;

import com.example.stock.common.PageResponse;
import com.example.stock.stock.dto.StockResponse;
import com.example.stock.stock.dto.CreateStockRequest;
import com.example.stock.stock.dto.UpdateStockRequest;

import jakarta.validation.Valid;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stocks")
public class StockController {

    private final StockService service;

    public StockController(StockService service) {
        this.service = service;
    }

    // GET /api/stocks?keyword=V&minPrice=30000&page=0&size=10&sort=price,desc
    @GetMapping
    public PageResponse<StockResponse> search(
            @RequestParam(defaultValue = "") String keyword,
            @RequestParam(defaultValue = "0") long minPrice,
            @PageableDefault(size = 10, sort = "symbol") Pageable pageable) {
        return service.search(keyword, minPrice, pageable);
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
