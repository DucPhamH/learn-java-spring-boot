package com.example.stock.config;

import com.example.stock.orderbook.OrderBookSnapshot;
import com.example.stock.stock.dto.StockResponse;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

/**
 * Tuần 7 – Ngày 2: cache lưu trong Redis.
 *
 * @EnableCaching bật các annotation @Cacheable / @CacheEvict.
 * Mỗi "cache" có một tên; trong Redis khóa có dạng  <tên cache>::<key>,  ví dụ  stock::SSI
 */
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    public static final String STOCK = "stock";
    public static final String ORDERBOOK = "orderbook";

    /**
     * Tuần 7 – Ngày 7: Redis lỗi khi đọc/ghi cache → CHỈ ghi log, coi như "không có trong cache" → chạy hàm, đọc Postgres.
     * Mặc định Spring ném lỗi ra ngoài → người xem giá nhận lỗi 500 chỉ vì cache hỏng.
     */
    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }

    @Bean
    RedisCacheManager cacheManager(RedisConnectionFactory redis,
                                   @Value("${app.cache.stock-ttl:60s}") Duration stockTtl,
                                   @Value("${app.cache.orderbook-ttl:30s}") Duration orderBookTtl) {
        RedisCacheConfiguration stock = RedisCacheConfiguration.defaultCacheConfig()
            .entryTtl(stockTtl)   // LƯỚI AN TOÀN: quên xóa cache thì tối đa 60 giây sau cũng tự đúng lại
            .serializeValuesWith(SerializationPair.fromSerializer(
                new JacksonJsonRedisSerializer<>(StockResponse.class)));   // lưu JSON dễ đọc: {"symbol":"SSI","price":30000}

        // Ngày 3: bảng giá. Được GHI MỚI mỗi khi sổ lệnh đổi (OrderBookBroadcaster), TTL chỉ là lưới an toàn.
        RedisCacheConfiguration orderBook = RedisCacheConfiguration.defaultCacheConfig()
            .entryTtl(orderBookTtl)
            .serializeValuesWith(SerializationPair.fromSerializer(
                new JacksonJsonRedisSerializer<>(OrderBookSnapshot.class)));

        // Ngày 7: Spring Data Redis 4 mặc định ghi cache BẤT ĐỒNG BỘ (put/evict trả về ngay, Redis ghi sau vài ms).
        // Hệ quả: vừa sửa giá xong, request kế tiếp vẫn có thể đọc được cache cũ (evict chưa kịp chạy).
        // immediateWrites(): chờ Redis ghi xong rồi mới đi tiếp → "xóa xong" là xóa thật.
        RedisCacheWriter writer = RedisCacheWriter.create(redis, config -> config.immediateWrites());

        return RedisCacheManager.builder(writer)
            .withCacheConfiguration(STOCK, stock)
            .withCacheConfiguration(ORDERBOOK, orderBook)
            // transactionAware: @CacheEvict trong một @Transactional chỉ thật sự xóa SAU KHI COMMIT.
            // Nếu xóa trước COMMIT, một request khác có thể đọc DB (giá cũ) và ghi lại vào cache ngay.
            .transactionAware()
            .build();
    }
}
