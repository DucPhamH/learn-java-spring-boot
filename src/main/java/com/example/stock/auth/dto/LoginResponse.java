package com.example.stock.auth.dto;

/**
 * accessToken:      JWT ngắn hạn (15 phút), gửi kèm mọi request API: "Authorization: Bearer <accessToken>"
 * tokenType:        luôn là "Bearer"
 * expiresIn:        access token còn sống bao nhiêu giây
 * refreshToken:     chuỗi ngẫu nhiên dài hạn (7 ngày), CHỈ dùng để gọi /api/auth/refresh xin cặp token mới
 * refreshExpiresIn: refresh token còn sống bao nhiêu giây
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn,
                            String refreshToken, long refreshExpiresIn) {}
