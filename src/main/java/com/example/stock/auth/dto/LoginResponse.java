package com.example.stock.auth.dto;

/**
 * accessToken: JWT ngắn hạn (15 phút), gửi kèm mọi request API: "Authorization: Bearer <accessToken>"
 * tokenType:   luôn là "Bearer"
 * expiresIn:   access token còn sống bao nhiêu giây
 *
 * Refresh token KHÔNG nằm ở đây — nó được gửi trong cookie HttpOnly "refresh_token".
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn) {}
