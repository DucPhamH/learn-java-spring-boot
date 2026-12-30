package com.example.stock;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StockRepository extends JpaRepository<Stock, Long> {

    // Spring tự sinh SQL từ tên hàm: SELECT ... FROM stocks WHERE symbol = ?
    Optional<Stock> findBySymbol(String symbol);

    // SELECT ... WHERE symbol = ? (chỉ trả về có hay không)
    boolean existsBySymbol(String symbol);
}
