package com.example.stock.config;

import com.example.stock.stock.dto.StockResponse;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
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
public class CacheConfig {

    public static final String STOCK = "stock";

    @Bean
    RedisCacheManager cacheManager(RedisConnectionFactory redis,
                                   @Value("${app.cache.stock-ttl:60s}") Duration stockTtl) {
        RedisCacheConfiguration stock = RedisCacheConfiguration.defaultCacheConfig()
            .entryTtl(stockTtl)   // LƯỚI AN TOÀN: quên xóa cache thì tối đa 60 giây sau cũng tự đúng lại
            .serializeValuesWith(SerializationPair.fromSerializer(
                new JacksonJsonRedisSerializer<>(StockResponse.class)));   // lưu JSON dễ đọc: {"symbol":"SSI","price":30000}

        return RedisCacheManager.builder(redis)
            .withCacheConfiguration(STOCK, stock)
            // transactionAware: @CacheEvict trong một @Transactional chỉ thật sự xóa SAU KHI COMMIT.
            // Nếu xóa trước COMMIT, một request khác có thể đọc DB (giá cũ) và ghi lại vào cache ngay.
            .transactionAware()
            .build();
    }
}
