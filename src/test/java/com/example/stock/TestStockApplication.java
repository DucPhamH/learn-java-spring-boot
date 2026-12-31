package com.example.stock;

import com.example.stock.support.TestcontainersConfig;

import org.springframework.boot.SpringApplication;

/**
 * Chạy app THẬT nhưng dùng một PostgreSQL mới tinh trong container (không cần docker compose up).
 * Tiện khi muốn thử migration mới mà không sợ làm hỏng DB dev.
 * Chạy: bấm Run trên hàm main trong VS Code.
 */
public class TestStockApplication {

    public static void main(String[] args) {
        SpringApplication.from(StockApplication::main).with(TestcontainersConfig.class).run(args);
    }
}
