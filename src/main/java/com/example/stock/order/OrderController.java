package com.example.stock.order;

import com.example.stock.common.PageResponse;
import com.example.stock.order.dto.OrderResponse;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;

import jakarta.validation.Valid;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/{username}/orders")
public class OrderController {

    private final OrderService service;
    private final OrderPlacementService placementService;

    public OrderController(OrderService service, OrderPlacementService placementService) {
        this.service = service;
        this.placementService = placementService;
    }

    // POST /api/users/an/orders
    //   Header: Idempotency-Key: <mã ngẫu nhiên do client tạo cho lần đặt lệnh này>
    //   Body:   {"symbol":"FPT","side":"BUY","quantity":10,"price":100000}
    // → 201 nếu tạo lệnh mới, 200 nếu đây là request gửi lặp (trả lại lệnh cũ)
    @PostMapping
    public ResponseEntity<PlaceOrderResponse> place(@PathVariable String username,
                                                    @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                    @Valid @RequestBody PlaceOrderRequest req) {
        PlaceOrderResponse result = placementService.placeWithRetry(username, idempotencyKey, req);
        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(result);
    }

    // POST /api/users/an/orders/5/cancel
    @PostMapping("/{orderId}/cancel")
    public PlaceOrderResponse cancel(@PathVariable String username, @PathVariable Long orderId) {
        return service.cancelOrder(username, orderId);
    }

    // GET /api/users/an/orders?page=0&size=10
    @GetMapping
    public PageResponse<OrderResponse> findByUser(
            @PathVariable String username,
            @PageableDefault(size = 10, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        return service.findByUser(username, pageable);
    }
}
