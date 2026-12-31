package com.example.stock.holding;

import com.example.stock.holding.dto.HoldingResponse;

import java.util.List;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/{username}/holdings")
public class HoldingController {

    private final HoldingRepository repository;

    public HoldingController(HoldingRepository repository) {
        this.repository = repository;
    }

    // GET /api/users/an/holdings → [{"symbol":"FPT","quantity":100}, ...]
    @GetMapping
    @Transactional(readOnly = true)
    public List<HoldingResponse> findByUser(@PathVariable String username) {
        return repository.findByUser_UsernameOrderByStock_SymbolAsc(username).stream()
            .map(HoldingResponse::from)
            .toList();
    }
}
