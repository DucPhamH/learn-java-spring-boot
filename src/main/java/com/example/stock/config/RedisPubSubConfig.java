package com.example.stock.config;

import com.example.stock.realtime.RealtimePublisher;
import com.example.stock.realtime.RealtimeRelay;

import java.util.concurrent.Executors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.support.TaskExecutorAdapter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/** Tuần 7 – Ngày 6: mỗi backend SUBSCRIBE kênh Redis "realtime" và giao tin cho RealtimeRelay. */
@Configuration
public class RedisPubSubConfig {

    @Bean
    RedisMessageListenerContainer realtimeListener(RedisConnectionFactory redis, RealtimeRelay relay) {
        var container = new RedisMessageListenerContainer();
        container.setConnectionFactory(redis);
        container.addMessageListener(relay, new ChannelTopic(RealtimePublisher.CHANNEL));   // SUBSCRIBE realtime
        // MỘT luồng xử lý tin → giữ đúng THỨ TỰ (bảng giá cũ không đè bảng giá mới).
        // Mặc định Spring mở luồng mới cho mỗi tin → hai tin đến sát nhau có thể bị gửi ngược thứ tự.
        container.setTaskExecutor(new TaskExecutorAdapter(Executors.newSingleThreadExecutor()));
        return container;
    }
}
