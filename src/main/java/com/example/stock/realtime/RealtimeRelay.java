package com.example.stock.realtime;

import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * Tuần 7 – Ngày 6: chạy trên MỖI backend, nghe kênh Redis "realtime" (đăng ký trong RedisPubSubConfig).
 * Nhận phong bì → gửi vào WebSocket của máy mình. Ai đang nối với máy này và đã đăng ký kênh đó thì nhận được.
 * Máy nào không có ai đăng ký kênh đó thì simple broker tự bỏ qua (giống Redis adapter của Socket.IO).
 */
@Component
public class RealtimeRelay implements MessageListener {

    private final SimpMessagingTemplate messaging;
    private final JsonMapper json;

    public RealtimeRelay(SimpMessagingTemplate messaging, JsonMapper json) {
        this.messaging = messaging;
        this.json = json;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        RealtimeEnvelope env = json.readValue(message.getBody(), RealtimeEnvelope.class);
        if (env.user() == null) {
            messaging.convertAndSend(env.destination(), (Object) env.payload());   // (Object): payload là Map, ép kiểu để Java biết đây là NỘI DUNG chứ không phải headers
        } else {
            messaging.convertAndSendToUser(env.user(), env.destination(), (Object) env.payload());
        }
    }
}
