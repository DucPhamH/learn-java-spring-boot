package com.example.stock.realtime;

import com.example.stock.orderbook.OrderBookChanged;
import com.example.stock.orderbook.OrderBookService;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sổ lệnh đổi → chụp lại bảng giá → đẩy vào /topic/orderbook/{mã} (Tuần 6, Ngày 7).
 *
 * AFTER_COMMIT: chỉ gửi khi thay đổi đã LƯU vào DB (như TradeBroadcaster).
 * REQUIRES_NEW: lúc này transaction cũ đã commit xong; muốn ĐỌC DB thì phải mở transaction mới
 * (Spring bắt buộc REQUIRES_NEW cho listener AFTER_COMMIT có @Transactional).
 *
 * Tuần 7 – Ngày 3: refresh() vừa tính bảng giá, vừa ghi đè cache Redis "orderbook::{mã}".
 * Phải là SAU COMMIT: nếu ghi cache trước mà transaction bị rollback, cache sẽ giữ bảng giá của một lệnh không tồn tại.
 */
@Component
public class OrderBookBroadcaster {

    private final OrderBookService orderBookService;
    private final SimpMessagingTemplate messaging;

    public OrderBookBroadcaster(OrderBookService orderBookService, SimpMessagingTemplate messaging) {
        this.orderBookService = orderBookService;
        this.messaging = messaging;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onOrderBookChanged(OrderBookChanged e) {
        messaging.convertAndSend("/topic/orderbook/" + e.symbol(), orderBookService.refresh(e.symbol()));
    }
}
