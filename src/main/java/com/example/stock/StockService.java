package com.example.stock;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StockService {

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
        return requireFound(store.get(symbol));
    }

    public Stock create(Stock stock) {
        if (store.putIfAbsent(stock.symbol(), stock) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        }
        return stock;
    }

    public Stock updatePrice(String symbol, long price) {
        return requireFound(
            store.computeIfPresent(symbol, (key, old) -> new Stock(key, price)));
    }

    public void delete(String symbol) {
        requireFound(store.remove(symbol));
    }

    private Stock requireFound(Stock stock) {
        if (stock == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return stock;
    }
}
