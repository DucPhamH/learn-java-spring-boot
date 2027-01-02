package com.example.stock.stock;

import static com.example.stock.config.CacheConfig.STOCK;

import com.example.stock.matching.TradeExecuted;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Tuần 7 – Ngày 2: xóa cache giá khi BỘ KHỚP LỆNH đổi giá.
 *
 * Vì sao cần: SettlementService gọi thẳng stock.changePrice(giá khớp), KHÔNG đi qua StockService,
 * nên @CacheEvict trên StockService.updatePrice không bao giờ chạy → cache giữ giá cũ tới khi hết TTL.
 *
 * Cách sửa: nghe sự kiện TradeExecuted (có từ Tuần 6). Giống TradeBroadcaster, chỉ chạy SAU KHI COMMIT:
 * nếu transaction khớp lệnh bị rollback thì giá không đổi, không cần xóa.
 */
@Component
public class StockCacheEvictor {

    private static final Logger log = LoggerFactory.getLogger(StockCacheEvictor.class);

    private final Cache stockCache;

    public StockCacheEvictor(CacheManager cacheManager) {
        this.stockCache = cacheManager.getCache(STOCK);
    }

    @TransactionalEventListener   // mặc định = AFTER_COMMIT
    public void on(TradeExecuted event) {
        // evictIfPresent: xóa NGAY (cache transactionAware sẽ hoãn evict() thường tới "sau commit",
        // mà lúc này đã là sau commit rồi).
        try {
            stockCache.evictIfPresent(event.symbol());
        } catch (RuntimeException e) {
            // Ngày 7: Redis chết → không xóa được. Không sao: TTL 60 giây sẽ tự làm cache đúng lại.
            log.warn("Không xóa được cache giá {} (Redis lỗi): {}", event.symbol(), e.getMessage());
        }
    }
}
