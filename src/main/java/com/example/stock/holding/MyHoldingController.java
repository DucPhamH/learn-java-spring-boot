package com.example.stock.holding;

import com.example.stock.holding.dto.HoldingResponse;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Danh mục cổ phiếu của CHÍNH người đang đăng nhập (lấy từ token, không từ URL). */
@RestController
@RequestMapping("/api/me/holdings")
public class MyHoldingController {

    private final HoldingRepository repository;

    public MyHoldingController(HoldingRepository repository) {
        this.repository = repository;
    }

    // GET /api/me/holdings → [{"symbol":"FPT","quantity":100}, ...]
    @GetMapping
    @Transactional(readOnly = true)
    public List<HoldingResponse> myHoldings(@AuthenticationPrincipal Jwt jwt) {
        return repository.findByUser_UsernameOrderByStock_SymbolAsc(jwt.getSubject()).stream()
            .map(HoldingResponse::from)
            .toList();
    }
}
