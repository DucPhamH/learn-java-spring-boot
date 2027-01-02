package com.example.stock.realtime;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tuần 7 – Ngày 6: thay vì gửi thẳng vào WebSocket của MÁY NÀY, bỏ tin vào "tổng đài" Redis.
 * Redis phát tin tới MỌI backend đang nghe kênh "realtime" (kể cả máy này) → RealtimeRelay trên từng máy
 * gửi tiếp cho những người đang nối WebSocket với máy đó.
 *
 * Trước Ngày 6: an nối máy A, binh nối máy B, lệnh khớp trên máy A → chỉ an nhận tin.
 * Sau Ngày 6:   máy nào khớp cũng PUBLISH vào Redis → cả A và B đều nhận → an và binh đều thấy.
 */
@Component
public class RealtimePublisher {

    public static final String CHANNEL = "realtime";

    private static final Logger log = LoggerFactory.getLogger(RealtimePublisher.class);
    private static final TypeReference<Map<String, Object>> AS_MAP = new TypeReference<>() { };

    private final StringRedisTemplate redis;
    private final JsonMapper json;        // Spring Boot tạo sẵn (cùng cấu hình với JSON của API)
    private final SimpMessagingTemplate local;   // dự phòng khi Redis chết (Ngày 7)

    public RealtimePublisher(StringRedisTemplate redis, JsonMapper json, SimpMessagingTemplate local) {
        this.redis = redis;
        this.json = json;
        this.local = local;
    }

    /** Kênh chung, ví dụ /topic/trades/SSI: ai đăng ký cũng nhận. */
    public void toTopic(String destination, Object payload) {
        publish(new RealtimeEnvelope(destination, null, json.convertValue(payload, AS_MAP)));
    }

    /** Kênh riêng, ví dụ /queue/orders của "an": chỉ các kết nối đăng nhập là an nhận. */
    public void toUser(String username, String destination, Object payload) {
        publish(new RealtimeEnvelope(destination, username, json.convertValue(payload, AS_MAP)));
    }

    private void publish(RealtimeEnvelope envelope) {
        try {
            // PUBLISH realtime "<phong bì JSON>"
            redis.convertAndSend(CHANNEL, json.writeValueAsString(envelope));
        } catch (DataAccessException e) {
            // Ngày 7: Redis chết → ít nhất người đang nối với MÁY NÀY vẫn nhận tin (như trước Ngày 6).
            // Người ở máy khác lỡ tin này; trang web tải lại bằng REST khi kết nối lại nên dữ liệu không sai.
            log.warn("Redis lỗi, chỉ gửi tin {} cho người trên máy này: {}", envelope.destination(), e.getMessage());
            if (envelope.user() == null) {
                local.convertAndSend(envelope.destination(), (Object) envelope.payload());
            } else {
                local.convertAndSendToUser(envelope.user(), envelope.destination(), (Object) envelope.payload());
            }
        }
    }
}
