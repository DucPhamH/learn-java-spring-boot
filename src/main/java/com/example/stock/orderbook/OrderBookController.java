package com.example.stock.orderbook;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/stocks/FPT/orderbook — ảnh chụp bảng giá lúc vào trang.
 * Sau đó trình duyệt nhận cập nhật qua WebSocket /topic/orderbook/FPT.
 * (Mẫu "REST lấy ảnh ban đầu, WebSocket cập nhật phần thay đổi".) Công khai: GET /api/stocks/** không cần đăng nhập.
 */
@RestController
public class OrderBookController {

    private final OrderBookService service;

    public OrderBookController(OrderBookService service) {
        this.service = service;
    }

    @GetMapping("/api/stocks/{symbol}/orderbook")
    public OrderBookSnapshot orderBook(@PathVariable String symbol) {
        return service.snapshot(symbol);
    }
}
