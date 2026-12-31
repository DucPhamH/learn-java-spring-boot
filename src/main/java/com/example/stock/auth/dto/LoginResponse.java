package com.example.stock.auth.dto;

/**
 * accessToken: chuỗi JWT, gửi kèm mọi request sau trong header "Authorization: Bearer <accessToken>"
 * tokenType:   luôn là "Bearer"
 * expiresIn:   token còn sống bao nhiêu giây
 */
public record LoginResponse(String accessToken, String tokenType, long expiresIn) {}
