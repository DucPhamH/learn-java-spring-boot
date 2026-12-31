# Learn Java Spring Boot — app đặt lệnh chứng khoán

[![CI](https://github.com/DucPhamH/learn-java-spring-boot/actions/workflows/ci.yml/badge.svg)](https://github.com/DucPhamH/learn-java-spring-boot/actions/workflows/ci.yml)

Project học Spring Boot 4 + Java 21: REST API, PostgreSQL + JPA + Flyway, xử lý đồng thời
(pessimistic / optimistic lock, idempotency), Spring Security + JWT, test với Testcontainers.

## Chạy

```bash
docker compose up -d          # PostgreSQL ở cổng 5433
./mvnw spring-boot:run        # API ở http://localhost:8080
./mvnw verify                 # chạy toàn bộ test (cần Docker) + báo cáo độ phủ target/site/jacoco/index.html
```

Tài khoản mẫu: `an` / `binh` (mật khẩu `matkhau123`), `admin` (`admin12345`).
