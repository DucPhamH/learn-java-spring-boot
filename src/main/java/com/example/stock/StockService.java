package com.example.stock;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class StockService {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    // Dữ liệu dùng chung cho mọi request (cố ý), nên phải dùng ConcurrentHashMap
    private final Map<String, Stock> store = new ConcurrentHashMap<>();

    public StockService() {
        // Dữ liệu mẫu để mở app lên là có cái xem ngay
        store.put("FPT", new Stock("FPT", 100_000));
        store.put("VNM", new Stock("VNM", 60_000));
    }

    public List<Stock> findAll() {
        return List.copyOf(store.values());
    }

    public Stock findBySymbol(String symbol) {
        return requireFound(symbol, store.get(symbol));
    }

    public Stock create(Stock stock) {
        if (store.putIfAbsent(stock.symbol(), stock) != null) {
            throw new DuplicateStockException(stock.symbol());
        }
        log.debug("Đã tạo mã {} giá {}", stock.symbol(), stock.price());
        return stock;
    }

    public Stock updatePrice(String symbol, long price) {
        return requireFound(symbol,
            store.computeIfPresent(symbol, (key, old) -> new Stock(key, price)));
    }

    public void delete(String symbol) {
        requireFound(symbol, store.remove(symbol));
    }

    private Stock requireFound(String symbol, Stock stock) {
        if (stock == null) {
            throw new StockNotFoundException(symbol);
        }
        return stock;
    }
}
