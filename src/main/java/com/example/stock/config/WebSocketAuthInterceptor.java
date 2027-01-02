package com.example.stock.config;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.stereotype.Component;

/**
 * "Bảo vệ cổng" cho WebSocket (Tuần 6, Ngày 6). Chạy với MỌI tin client gửi lên server.
 *
 * Vì sao không dùng lại filter JWT của tuần 4? Trình duyệt KHÔNG cho gắn header Authorization
 * vào request mở WebSocket. Nên client gửi token trong khung STOMP CONNECT (tin đầu tiên sau khi mở kết nối):
 *
 *     CONNECT
 *     Authorization: Bearer eyJhbGciOi...
 *
 *  - CONNECT:   kiểm tra token (giống BearerTokenAuthenticationFilter) → gắn "người này là an" vào kết nối.
 *               Sai / thiếu / hết hạn → từ chối, server đóng kết nối.
 *  - SUBSCRIBE: chỉ cho đăng ký /topic/... (kênh chung) và /user/queue/... (kênh riêng của CHÍNH MÌNH).
 */
@Component
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private final JwtDecoder jwtDecoder;                       // bean có sẵn từ tuần 4 (JwtConfig)
    private final JwtAuthenticationConverter jwtConverter;     // bean có sẵn: Jwt → người dùng + quyền

    public WebSocketAuthInterceptor(JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtConverter) {
        this.jwtDecoder = jwtDecoder;
        this.jwtConverter = jwtConverter;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor stomp = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (stomp == null || stomp.getCommand() == null) {
            return message;                                    // tin nội bộ (heartbeat...) → cho qua
        }
        switch (stomp.getCommand()) {
            case CONNECT -> authenticate(stomp);
            case SUBSCRIBE -> checkSubscription(stomp);
            default -> { }
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor stomp) {
        String header = stomp.getFirstNativeHeader("Authorization");   // header CỦA KHUNG STOMP, không phải HTTP
        if (header == null || !header.startsWith("Bearer ")) {
            throw new BadCredentialsException("Thiếu access token khi kết nối WebSocket");
        }
        try {
            Jwt jwt = jwtDecoder.decode(header.substring("Bearer ".length()));   // sai chữ ký / hết hạn → JwtException
            stomp.setUser(jwtConverter.convert(jwt));          // từ giờ kết nối này thuộc về jwt.getSubject() (vd "an")
        } catch (JwtException e) {
            throw new BadCredentialsException("Access token không hợp lệ hoặc đã hết hạn");
        }
    }

    private void checkSubscription(StompHeaderAccessor stomp) {
        String destination = stomp.getDestination();
        boolean allowed = destination != null
            && (destination.startsWith("/topic/") || destination.startsWith("/user/queue/"));
        if (!allowed) {
            // Chặn đăng ký thẳng /queue/orders-user{sessionId}: đó là "hộp thư thật" Spring tạo cho từng kết nối.
            // Đoán được mã kết nối của người khác mà không chặn → đọc trộm tin của họ.
            throw new AccessDeniedException("Không được đăng ký kênh " + destination);
        }
    }
}
