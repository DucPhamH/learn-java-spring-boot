package com.example.stock.admin;

import com.example.stock.common.PageResponse;
import com.example.stock.holding.HoldingRepository;
import com.example.stock.holding.dto.HoldingResponse;
import com.example.stock.order.OrderService;
import com.example.stock.order.dto.OrderResponse;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API cho quản trị viên: xem lệnh / danh mục của BẤT KỲ ai.
 * Có {username} trong URL — được phép, vì CHỈ ADMIN gọi được (kiểm tra bằng @PreAuthorize).
 * Tách riêng đường /api/admin/... thay vì trộn quyền admin vào API của người dùng thường.
 */
@RestController
@RequestMapping("/api/admin/users/{username}")
@PreAuthorize("hasRole('ADMIN')")      // áp cho MỌI hàm trong class: không phải ADMIN → 403
public class AdminController {

    private final OrderService orderService;
    private final HoldingRepository holdingRepository;

    public AdminController(OrderService orderService, HoldingRepository holdingRepository) {
        this.orderService = orderService;
        this.holdingRepository = holdingRepository;
    }

    // GET /api/admin/users/binh/orders
    @GetMapping("/orders")
    public PageResponse<OrderResponse> ordersOf(
            @PathVariable String username,
            @PageableDefault(size = 10, sort = {"createdAt", "id"}, direction = Sort.Direction.DESC) Pageable pageable) {
        return orderService.findByUser(username, pageable);
    }

    // GET /api/admin/users/binh/holdings
    @GetMapping("/holdings")
    @Transactional(readOnly = true)
    public List<HoldingResponse> holdingsOf(@PathVariable String username) {
        return holdingRepository.findByUser_UsernameOrderByStock_SymbolAsc(username).stream()
            .map(HoldingResponse::from)
            .toList();
    }
}
