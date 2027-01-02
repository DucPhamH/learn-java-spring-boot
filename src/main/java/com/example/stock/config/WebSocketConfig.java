package com.example.stock.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * WebSocket + STOMP (Tuần 6, Ngày 5).
 *
 *   - Trình duyệt kết nối tới  ws://localhost:8080/ws
 *   - Đăng ký theo dõi một "kênh", vd  /topic/trades/FPT
 *   - Server gửi tin vào kênh đó → mọi ai đang theo dõi đều nhận được, không cần F5
 *
 * Giống socket.io bên Node: io.to("FPT").emit(...) ↔ messaging.convertAndSend("/topic/trades/FPT", ...)
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final String allowedOrigin;
    private final WebSocketAuthInterceptor authInterceptor;

    public WebSocketConfig(@Value("${app.cors.allowed-origin}") String allowedOrigin,
                           WebSocketAuthInterceptor authInterceptor) {
        this.allowedOrigin = allowedOrigin;
        this.authInterceptor = authInterceptor;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")                  // địa chỉ để mở kết nối WebSocket
            .setAllowedOrigins(allowedOrigin);       // chỉ cho web của mình (Next.js) kết nối, giống CORS
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // "Bưu điện" có sẵn trong bộ nhớ của Spring: nhận tin server gửi vào /topic/... hoặc /queue/...
        // rồi chuyển cho mọi client đang đăng ký kênh đó.
        // /topic = kênh chung cho nhiều người; /queue = kênh riêng từng người (Ngày 6)
        registry.enableSimpleBroker("/topic", "/queue");
        // Tin client GỬI LÊN server (nếu có) phải bắt đầu bằng /app — tuần này chưa dùng
        registry.setApplicationDestinationPrefixes("/app");
    }

    /** Mọi tin client gửi lên (CONNECT, SUBSCRIBE...) đi qua "bảo vệ cổng" trước (Ngày 6). */
    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authInterceptor);
    }
}
