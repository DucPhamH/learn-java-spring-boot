package com.example.stock.trade;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TradeRepository extends JpaRepository<Trade, Long> {

    List<Trade> findByStock_IdOrderByIdAsc(Long stockId);
}
