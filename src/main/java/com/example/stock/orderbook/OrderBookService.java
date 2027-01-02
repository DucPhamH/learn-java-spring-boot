package com.example.stock.orderbook;

import com.example.stock.order.OrderRepository;
import com.example.stock.order.OrderStatus;
import com.example.stock.stock.Stock;
import com.example.stock.stock.StockRepository;
import com.example.stock.stock.exception.StockNotFoundException;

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

    @Transactional(readOnly = true)
    public OrderBookSnapshot snapshot(String symbol) {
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
