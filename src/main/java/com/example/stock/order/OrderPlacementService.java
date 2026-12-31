package com.example.stock.order;

import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

/**
 * Bọc OrderService.placeOrder bằng vòng THỬ LẠI khi gặp xung đột optimistic lock.
 *
 * Vì sao là class riêng, không đặt vòng lặp trong placeOrder?
 *  - Mỗi lần thử phải là MỘT TRANSACTION MỚI để đọc lại version mới nhất.
 *    Transaction cũ đã hỏng (rollback) sau khi gặp xung đột, không dùng tiếp được.
 *  - Gọi orderService.placeOrder(...) từ class KHÁC thì mới đi qua proxy @Transactional
 *    (gọi nội bộ trong cùng class thì @Transactional bị bỏ qua — bẫy đã học ở tuần 2).
 */
@Service
public class OrderPlacementService {

    private static final Logger log = LoggerFactory.getLogger(OrderPlacementService.class);
    private static final int MAX_ATTEMPTS = 5;

    private final OrderService orderService;

    public OrderPlacementService(OrderService orderService) {
        this.orderService = orderService;
    }

    public PlaceOrderResponse placeWithRetry(String username, PlaceOrderRequest req) {
        for (int attempt = 1; ; attempt++) {
            try {
                return orderService.placeOrder(username, req);   // mỗi lần gọi = 1 transaction mới
            } catch (OptimisticLockingFailureException e) {
                if (attempt == MAX_ATTEMPTS) {
                    throw e;                                       // hết lượt → để handler trả 409
                }
                log.debug("{} xung đột version, thử lại lần {}", username, attempt + 1);
            }
        }
    }
}
