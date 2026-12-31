package com.example.stock.order;

import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;
import com.example.stock.order.exception.InvalidIdempotencyKeyException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

/**
 * Lớp NGOÀI transaction, bọc OrderService.placeOrder:
 *  1. Kiểm tra Idempotency-Key hợp lệ
 *  2. Thử lại khi xung đột optimistic lock (Ngày 3)
 *  3. Lưới an toàn cho idempotency: nếu DB báo trùng key (UNIQUE) thì trả lại lệnh cũ (Ngày 6)
 *
 * Vì sao phải ở NGOÀI transaction?
 *  - Mỗi lần thử phải là một transaction mới.
 *  - Sau khi DB báo lỗi UNIQUE, transaction đó đã hỏng và bị rollback, không đọc tiếp được;
 *    phải mở transaction MỚI (findReplay) để đọc lệnh mà request kia vừa tạo.
 */
@Service
public class OrderPlacementService {

    private static final Logger log = LoggerFactory.getLogger(OrderPlacementService.class);
    private static final int MAX_ATTEMPTS = 5;

    private final OrderService orderService;

    public OrderPlacementService(OrderService orderService) {
        this.orderService = orderService;
    }

    public PlaceOrderResponse placeWithRetry(String username, String idempotencyKey, PlaceOrderRequest req) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 64) {
            throw new InvalidIdempotencyKeyException();
        }
        for (int attempt = 1; ; attempt++) {
            try {
                return orderService.placeOrder(username, idempotencyKey, req);   // mỗi lần = 1 transaction mới
            } catch (OptimisticLockingFailureException e) {
                if (attempt == MAX_ATTEMPTS) {
                    throw e;                                                      // hết lượt → 409
                }
                log.debug("{} xung đột version, thử lại lần {}", username, attempt + 1);
            } catch (DataIntegrityViolationException e) {
                // Trùng (user_id, idempotency_key): một request khác cùng key vừa tạo lệnh xong.
                // Transaction của mình đã rollback (tiền không bị trừ) → đọc lệnh kia và trả lại.
                log.info("{} trùng Idempotency-Key {} ở tầng DB → trả lại lệnh đã có", username, idempotencyKey);
                return orderService.findReplay(username, idempotencyKey, req);
            }
        }
    }
}
