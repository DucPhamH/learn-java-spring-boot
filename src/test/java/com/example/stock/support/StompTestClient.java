package com.example.stock.support;

import java.lang.reflect.Type;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

/** Kết nối WebSocket + STOMP tới server trong test, giống trình duyệt sẽ làm (Tuần 6, Ngày 5–6). */
public class StompTestClient implements AutoCloseable {

    private final WebSocketStompClient client;
    private StompSession session;

    public StompTestClient() {
        client = new WebSocketStompClient(new StandardWebSocketClient());
        client.setMessageConverter(new JacksonJsonMessageConverter());   // JSON ↔ Map
    }

    /** Mở kết nối, gửi khung CONNECT kèm "Authorization: Bearer <token>" (token null = không gửi). */
    public CompletableFuture<StompSession> connectAsync(int port, String accessToken) {
        StompHeaders connectHeaders = new StompHeaders();
        if (accessToken != null) {
            connectHeaders.add("Authorization", "Bearer " + accessToken);
        }
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), connectHeaders,
                new StompSessionHandlerAdapter() {})
            .thenApply(s -> session = s);
    }

    public StompTestClient connect(int port, String accessToken) throws Exception {
        connectAsync(port, accessToken).get(5, TimeUnit.SECONDS);
        return this;
    }

    /** Đăng ký một kênh; mọi tin tới kênh đó được bỏ vào hàng đợi trả về. */
    public BlockingQueue<Map<String, Object>> subscribe(String destination) throws InterruptedException {
        BlockingQueue<Map<String, Object>> inbox = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return Map.class;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void handleFrame(StompHeaders headers, Object payload) {
                inbox.add((Map<String, Object>) payload);
            }
        });
        Thread.sleep(300);   // chờ server ghi nhận đăng ký (SUBSCRIBE gửi đi bất đồng bộ)
        return inbox;
    }

    public boolean isConnected() {
        return session != null && session.isConnected();
    }

    @Override
    public void close() {
        if (isConnected()) {
            session.disconnect();
        }
        client.stop();
    }
}
