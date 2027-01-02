package com.example.stock.orderbook;

import static com.example.stock.config.CacheConfig.ORDERBOOK;

import com.example.stock.order.OrderRepository;
import com.example.stock.order.OrderStatus;
import com.example.stock.stock.Stock;
import com.example.stock.stock.StockRepository;
import com.example.stock.stock.exception.StockNotFoundException;

import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderBookService {

    /** Số mức giá mỗi phía — bảng giá chứng khoán Việt Nam hiện 3 mức. */
    public static final int DEPTH = 3;

    private final StockRepository stockRepository;
    private final OrderRepository orderRepository;

    public OrderBookService(StockRepository stockRepository, OrderRepository orderRepository) {
        this.stockRepository = stockRepository;
        this.orderRepository = orderRepository;
    }

    /**
     * Người xem (REST) gọi hàm này. Tuần 7 – Ngày 3: có "orderbook::SSI" trong Redis → trả luôn (0 SQL).
     * Chưa có (lần đầu, hoặc hết TTL) → tính từ Postgres rồi lưu lại.
     */
    @Cacheable(cacheNames = ORDERBOOK, key = "#symbol.toUpperCase()")
    @Transactional(readOnly = true)
    public OrderBookSnapshot snapshot(String symbol) {
        return load(symbol);
    }

    /**
     * Sổ lệnh VỪA ĐỔI (sau COMMIT) → tính lại từ Postgres và GHI ĐÈ cache (@CachePut: luôn chạy hàm).
     * Gọi từ OrderBookBroadcaster: tính MỘT lần, dùng cho cả Redis lẫn WebSocket.
     * Nhờ vậy người xem gần như luôn đọc được từ Redis, không phải chờ một lần tính lại sau mỗi lệnh.
     */
    @CachePut(cacheNames = ORDERBOOK, key = "#symbol.toUpperCase()")
    @Transactional(readOnly = true)
    public OrderBookSnapshot refresh(String symbol) {
        return load(symbol);
    }

    private OrderBookSnapshot load(String symbol) {
        Stock stock = stockRepository.findBySymbol(symbol.toUpperCase())
            .orElseThrow(() -> new StockNotFoundException(symbol));
        var depth = PageRequest.of(0, DEPTH);
        return new OrderBookSnapshot(
            stock.getSymbol(),
            stock.getPrice(),                                                    // giá khớp gần nhất (settle cập nhật)
            orderRepository.findBidLevels(stock.getId(), OrderStatus.OPEN, depth),
            orderRepository.findAskLevels(stock.getId(), OrderStatus.OPEN, depth));
    }
}
