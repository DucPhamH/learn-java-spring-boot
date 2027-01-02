package com.example.stock.realtime;

import com.example.stock.matching.TradeExecuted;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Nghe sự kiện "vừa khớp" và đẩy ra WebSocket.
 *
 * QUAN TRỌNG: AFTER_COMMIT — chỉ chạy khi transaction khớp lệnh đã LƯU THÀNH CÔNG vào DB.
 * Nếu transaction bị rollback (lỗi giữa chừng) thì hàm này KHÔNG BAO GIỜ chạy
 * → màn hình người dùng không bao giờ hiện một giao dịch không có thật trong DB.
 */
@Component
public class TradeBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(TradeBroadcaster.class);

    private final SimpMessagingTemplate messaging;   // bean Spring có sẵn để gửi tin vào một kênh

    public TradeBroadcaster(SimpMessagingTemplate messaging) {
        this.messaging = messaging;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTrade(TradeExecuted e) {
        // Kênh CHUNG: ai đang xem mã này cũng nhận (không có tên người)
        String destination = "/topic/trades/" + e.symbol();
        messaging.convertAndSend(destination, TradeMessage.from(e));   // object → JSON tự động

        // Kênh RIÊNG (Ngày 6): chỉ người mua / người bán nhận tin về lệnh của chính họ.
        // convertAndSendToUser("an", "/queue/orders", ...) → chỉ các kết nối đã đăng nhập là "an" nhận được.
        messaging.convertAndSendToUser(e.buy().username(), "/queue/orders", OrderUpdateMessage.of(e, e.buy()));
        messaging.convertAndSendToUser(e.sell().username(), "/queue/orders", OrderUpdateMessage.of(e, e.sell()));

        log.debug("Đã đẩy {} {} x {} tới {} và báo riêng {}, {}", e.symbol(), e.quantity(), e.price(),
            destination, e.buy().username(), e.sell().username());
    }
}
