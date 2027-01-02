package com.example.stock.realtime;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.stock.auth.JwtService;
import com.example.stock.support.StompTestClient;
import com.example.stock.support.TestData;
import com.example.stock.support.TestcontainersConfig;
import com.example.stock.user.User;

import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Tuần 7 – Ngày 6: tin do MỘT BACKEND KHÁC bỏ vào Redis vẫn tới được người đang nối WebSocket với máy này.
 * "Backend khác" được giả lập bằng cách PUBLISH thẳng vào kênh Redis "realtime" (y như máy B sẽ làm).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfig.class)
class RedisRelayTest {

    @LocalServerPort int port;
    @Autowired StringRedisTemplate redis;
    @Autowired JwtService jwtService;
    @Autowired TestData testData;

    @Test
    void topicMessagePublishedByAnotherBackend_reachesClientsHere() throws Exception {
        User viewer = testData.newUser(0);
        try (var client = new StompTestClient().connect(port, jwtService.createAccessToken(viewer))) {
            BlockingQueue<Map<String, Object>> inbox = client.subscribe("/topic/trades/ZZZ");

            redis.convertAndSend("realtime",
                "{\"destination\":\"/topic/trades/ZZZ\",\"user\":null,\"payload\":{\"symbol\":\"ZZZ\",\"price\":12345}}");

            assertThat(inbox.poll(5, TimeUnit.SECONDS)).containsEntry("symbol", "ZZZ").containsEntry("price", 12345);
        }
    }

    @Test
    void privateMessage_onlyReachesThatUser() throws Exception {
        User an = testData.newUser(0), binh = testData.newUser(0);
        try (var anClient = new StompTestClient().connect(port, jwtService.createAccessToken(an));
             var binhClient = new StompTestClient().connect(port, jwtService.createAccessToken(binh))) {
            var anInbox = anClient.subscribe("/user/queue/orders");
            var binhInbox = binhClient.subscribe("/user/queue/orders");

            redis.convertAndSend("realtime", "{\"destination\":\"/queue/orders\",\"user\":\"" + an.getUsername()
                + "\",\"payload\":{\"orderId\":1,\"status\":\"FILLED\"}}");

            assertThat(anInbox.poll(5, TimeUnit.SECONDS)).containsEntry("status", "FILLED");
            assertThat(binhInbox.poll(1, TimeUnit.SECONDS)).as("binh không được thấy tin riêng của an").isNull();
        }
    }
}
