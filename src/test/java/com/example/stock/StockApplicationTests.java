package com.example.stock;

import com.example.stock.support.TestcontainersConfig;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfig.class)   // DB riêng cho test (Testcontainers), không dùng DB dev
class StockApplicationTests {

	@Test
	void contextLoads() {
	}

}
