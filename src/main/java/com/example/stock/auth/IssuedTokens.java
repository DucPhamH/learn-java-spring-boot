package com.example.stock.auth;

/**
 * Kết quả cấp token (dùng NỘI BỘ giữa service và controller, không trả thẳng ra JSON).
 * Controller sẽ:
 *   - đưa accessToken vào body JSON (frontend giữ trong bộ nhớ)
 *   - đưa refreshToken vào cookie HttpOnly (JavaScript không đọc được → an toàn hơn trước XSS)
 */
public record IssuedTokens(String accessToken, long accessExpiresIn,
                           String refreshToken, long refreshExpiresIn) {}
