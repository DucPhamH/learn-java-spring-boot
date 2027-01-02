package com.example.stock.realtime;

import static com.example.stock.config.CacheConfig.ORDERBOOK;

import com.example.stock.orderbook.OrderBookChanged;
import com.example.stock.orderbook.OrderBookService;
import com.example.stock.orderbook.OrderBookSnapshot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Sổ lệnh đổi → chụp lại bảng giá → ghi Redis + đẩy vào /topic/orderbook/{mã} (Tuần 6 – Ngày 7, Tuần 7 – Ngày 3).
 *
 * Tuần 7 – Ngày 7 (sửa lỗi kẹt kết nối DB):
 *   Bản cũ chụp bảng giá SAU COMMIT bằng một transaction MỚI (REQUIRES_NEW). Nhưng lúc đó kết nối DB
 *   của transaction cũ CHƯA được trả về pool → mỗi lệnh cần 2 kết nối cùng lúc.
 *   10 lệnh đồng thời = giữ hết 10 kết nối, cả 10 cùng chờ kết nối thứ 11 → kẹt 30 giây rồi lỗi.
 *
 * Bản mới chia 2 bước, KHÔNG cần kết nối thứ hai:
 *   ① BEFORE_COMMIT: chụp bảng giá NGAY TRONG transaction đang chạy (cùng kết nối, thấy luôn lệnh vừa đặt).
 *   ② Sau COMMIT: ghi bảng giá đã chụp vào Redis, rồi gửi qua WebSocket.
 *   Transaction bị rollback → bước ① không chạy → không ghi cache, không gửi gì.
 */
@Component
public class OrderBookBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(OrderBookBroadcaster.class);

    private final OrderBookService orderBookService;
    private final RealtimePublisher messaging;   // Tuần 7 – Ngày 6: qua Redis → mọi backend
    private final Cache orderBookCache;

    public OrderBookBroadcaster(OrderBookService orderBookService, RealtimePublisher messaging, CacheManager cacheManager) {
        this.orderBookService = orderBookService;
        this.messaging = messaging;
        // Lấy cache Redis "thật", bỏ lớp transactionAware: mình đã tự chọn thời điểm (sau COMMIT) rồi.
        // Nếu giữ lớp đó, put() gọi trong afterCommit sẽ bị hoãn tới "sau commit" của một transaction đã xong → không bao giờ chạy.
        Cache cache = cacheManager.getCache(ORDERBOOK);
        this.orderBookCache = cache instanceof TransactionAwareCacheDecorator tx ? tx.getTargetCache() : cache;
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onOrderBookChanged(OrderBookChanged e) {
        OrderBookSnapshot snapshot = orderBookService.loadFresh(e.symbol());     // ① trong transaction hiện tại
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {                                           // ② đã lưu chắc
                try {
                    orderBookCache.put(snapshot.symbol(), snapshot);
                } catch (RuntimeException ex) {
                    // Redis chết: lệnh đã COMMIT rồi, không được làm hỏng request. TTL/lần đọc sau sẽ tự đúng lại.
                    log.warn("Không ghi được bảng giá {} vào Redis: {}", snapshot.symbol(), ex.getMessage());
                }
                messaging.toTopic("/topic/orderbook/" + snapshot.symbol(), snapshot);
            }
        });
    }
}
