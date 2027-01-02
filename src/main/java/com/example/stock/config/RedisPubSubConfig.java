package com.example.stock.config;

import com.example.stock.realtime.RealtimePublisher;
import com.example.stock.realtime.RealtimeRelay;

import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.support.TaskExecutorAdapter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/** Tuần 7 – Ngày 6: mỗi backend SUBSCRIBE kênh Redis "realtime" và giao tin cho RealtimeRelay. */
@Configuration
public class RedisPubSubConfig {

    private static final Logger log = LoggerFactory.getLogger(RedisPubSubConfig.class);

    @Bean
    RedisMessageListenerContainer realtimeListener(RedisConnectionFactory redis, RealtimeRelay relay) {
        var container = new RetryingListenerContainer();
        container.setConnectionFactory(redis);
        container.addMessageListener(relay, new ChannelTopic(RealtimePublisher.CHANNEL));   // SUBSCRIBE realtime
        // MỘT luồng xử lý tin → giữ đúng THỨ TỰ (bảng giá cũ không đè bảng giá mới).
        // Mặc định Spring mở luồng mới cho mỗi tin → hai tin đến sát nhau có thể bị gửi ngược thứ tự.
        container.setTaskExecutor(new TaskExecutorAdapter(Executors.newSingleThreadExecutor()));
        return container;
    }

    /**
     * Ngày 7: bản mặc định ném lỗi khi khởi động mà Redis đang chết → CẢ APP không khởi động được.
     * Bản này: lỗi thì ghi log, rồi tự thử lại mỗi 5 giây ở luồng nền; app vẫn khởi động bình thường.
     * (Đã nghe được rồi mà Redis chết giữa chừng thì container tự kết nối lại — có sẵn trong Spring Data Redis.)
     */
    static class RetryingListenerContainer extends RedisMessageListenerContainer {

        @Override
        public void start() {
            try {
                super.start();
                log.info("Đã nghe kênh Redis '{}'", RealtimePublisher.CHANNEL);
            } catch (RuntimeException e) {
                log.warn("Chưa nghe được Redis ({}), thử lại sau 5 giây", e.getMessage());
                super.stop();                                    // lần lỗi để container dở dang → tắt hẳn rồi mới thử lại
                Thread.ofVirtual().name("redis-subscribe-retry").start(() -> {
                    try {
                        Thread.sleep(5_000);
                    } catch (InterruptedException ie) {
                        return;
                    }
                    start();
                });
            }
        }
    }
}
