package com.example.stock.order;

import com.example.stock.common.PageResponse;
import com.example.stock.order.dto.OrderResponse;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;
import com.example.stock.ratelimit.RateLimiter;

import java.time.Duration;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lệnh của CHÍNH người đang đăng nhập.
 * Người dùng là ai → lấy từ token (jwt.getSubject()), KHÔNG lấy từ URL.
 * → an không thể thao tác trên lệnh/ví của binh dù biết tên (chống IDOR).
 */
@RestController
@RequestMapping("/api/me/orders")
public class MyOrderController {

    private final OrderService service;
    private final OrderPlacementService placementService;

    private final RateLimiter rateLimiter;
    private final int maxOrders;
    private final Duration ordersWindow;

    public MyOrderController(OrderService service, OrderPlacementService placementService, RateLimiter rateLimiter,
                             @Value("${app.rate-limit.orders:10}") int maxOrders,
                             @Value("${app.rate-limit.orders-window:1s}") Duration ordersWindow) {
        this.rateLimiter = rateLimiter;
        this.maxOrders = maxOrders;
        this.ordersWindow = ordersWindow;
        this.service = service;
        this.placementService = placementService;
    }

    // POST /api/me/orders   Header: Authorization: Bearer <token>, Idempotency-Key: <mã>
    @PostMapping
    public ResponseEntity<PlaceOrderResponse> place(@AuthenticationPrincipal Jwt jwt,
                                                    @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                    @Valid @RequestBody PlaceOrderRequest req) {
        // Tuần 7 – Ngày 4: mỗi người tối đa 10 lệnh / giây (bot spam lệnh → 429)
        rateLimiter.acquire("rate:orders:" + jwt.getSubject(), maxOrders, ordersWindow);
        PlaceOrderResponse result = placementService.place(jwt.getSubject(), idempotencyKey, req);   // đặt + khớp
        HttpStatus status = result.replayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(result);
    }

    // POST /api/me/orders/5/cancel
    @PostMapping("/{orderId}/cancel")
    public PlaceOrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long orderId) {
        // Lệnh không thuộc về người gọi → OrderService trả 404 (không tiết lộ lệnh đó có tồn tại)
        return service.cancelOrder(jwt.getSubject(), orderId);
    }

    // GET /api/me/orders?page=0&size=10
    @GetMapping
    public PageResponse<OrderResponse> myOrders(
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 10, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        return service.findByUser(jwt.getSubject(), pageable);
    }
}
