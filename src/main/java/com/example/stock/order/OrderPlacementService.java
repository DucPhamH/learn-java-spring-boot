package com.example.stock.order;

import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;
import com.example.stock.matching.MatchingService;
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
    private final MatchingService matchingService;

    public OrderPlacementService(OrderService orderService, MatchingService matchingService) {
        this.orderService = orderService;
        this.matchingService = matchingService;
    }

    /**
     * Đặt lệnh rồi KHỚP (Tuần 6, Ngày 3) — hai transaction nối tiếp:
     *   ① placeOrder: giữ tiền / cổ phiếu, lưu lệnh → COMMIT (lệnh đã chắc chắn tồn tại)
     *   ② match: khóa mã cổ phiếu, khớp mọi cặp lệnh chéo giá → COMMIT
     * Tách hai vì thứ tự khóa khác nhau (① bắt đầu từ users, ② bắt đầu từ stocks).
     */
    public PlaceOrderResponse place(String username, String idempotencyKey, PlaceOrderRequest req) {
        PlaceOrderResponse placed = placeWithRetry(username, idempotencyKey, req);
        if (placed.replayed()) {
            return placed;                                   // gửi lặp: lệnh đã khớp (hoặc không) từ lần đầu
        }
        try {
            if (matchingService.match(placed.order().symbol()).isEmpty()) {
                return placed;                               // không khớp gì → response vẫn đúng
            }
        } catch (RuntimeException e) {
            // Lệnh ĐÃ được lưu an toàn ở ①. Khớp lỗi (vd chờ khóa quá lâu) không làm mất lệnh:
            // bộ khớp quét CẢ sổ lệnh, nên lần đặt lệnh tiếp theo của mã này sẽ khớp nốt.
            log.warn("Khớp {} lỗi, lệnh #{} vẫn chờ: {}", placed.order().symbol(), placed.order().id(), e.toString());
            return placed;
        }
        return orderService.reload(username, placed.order().id());   // trạng thái + số dư SAU khi khớp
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
