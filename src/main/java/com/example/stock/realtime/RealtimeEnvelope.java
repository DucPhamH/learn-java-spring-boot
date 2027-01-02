package com.example.stock.realtime;

import java.util.Map;

/**
 * Tuần 7 – Ngày 6: "phong bì" gửi qua Redis Pub/Sub giữa các backend.
 *
 *   destination = gửi tới kênh nào, ví dụ "/topic/trades/SSI" hoặc "/queue/orders"
 *   user        = null → kênh chung (ai đăng ký cũng nhận); có tên → chỉ gửi riêng người đó
 *   payload     = nội dung tin (dạng JSON object)
 *
 * Ví dụ trong Redis:
 *   {"destination":"/queue/orders","user":"an","payload":{"orderId":604,"status":"FILLED",...}}
 */
public record RealtimeEnvelope(String destination, String user, Map<String, Object> payload) {
}
