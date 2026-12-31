package com.example.stock.matching;

import com.example.stock.order.BookEntry;
import com.example.stock.order.OrderRepository;
import com.example.stock.order.OrderStatus;
import com.example.stock.stock.Stock;
import com.example.stock.stock.StockRepository;
import com.example.stock.stock.exception.StockNotFoundException;
import com.example.stock.trade.Trade;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * BỘ KHỚP LỆNH (Tuần 6, Ngày 3).
 *
 * Luật: ưu tiên GIÁ, rồi ưu tiên THỜI GIAN.
 *   - Lệnh mua tốt nhất = giá cao nhất; lệnh bán tốt nhất = giá thấp nhất; cùng giá thì ai đặt trước.
 *   - Giá mua tốt nhất ≥ giá bán tốt nhất → khớp (SettlementService), lặp lại.
 *   - Giá mua tốt nhất < giá bán tốt nhất → sổ lệnh "không chéo", dừng.
 *
 * Quét CẢ sổ lệnh của mã, không chỉ lệnh vừa đặt → lần khớp trước lỡ bị lỗi thì lần sau làm nốt.
 */
@Service
public class MatchingService {

    private static final Logger log = LoggerFactory.getLogger(MatchingService.class);
    private static final int MAX_TRADES_PER_RUN = 100;           // chặn vòng lặp vô tận nếu có bug
    private static final PageRequest ONLY_FIRST = PageRequest.of(0, 1);

    private final StockRepository stockRepository;
    private final OrderRepository orderRepository;
    private final SettlementService settlementService;

    public MatchingService(StockRepository stockRepository, OrderRepository orderRepository,
                           SettlementService settlementService) {
        this.stockRepository = stockRepository;
        this.orderRepository = orderRepository;
        this.settlementService = settlementService;
    }

    @Transactional
    public List<Trade> match(String symbol) {
        // ① Khóa dòng mã cổ phiếu → mỗi lúc chỉ MỘT bộ khớp cho mã này (hai bộ khớp song song
        //    có thể cùng chọn một lệnh bán tốt nhất và khớp nó hai lần)
        Stock stock = stockRepository.findBySymbolForUpdate(symbol.toUpperCase())
            .orElseThrow(() -> new StockNotFoundException(symbol));

        List<Trade> trades = new ArrayList<>();
        for (int i = 0; i < MAX_TRADES_PER_RUN; i++) {
            // ② Đỉnh hai phía của sổ lệnh (Hibernate tự flush các thay đổi của vòng trước trước khi truy vấn)
            Optional<BookEntry> buy = first(orderRepository.findBestBuys(stock.getId(), OrderStatus.OPEN, ONLY_FIRST));
            Optional<BookEntry> sell = first(orderRepository.findBestSells(stock.getId(), OrderStatus.OPEN, ONLY_FIRST));
            if (buy.isEmpty() || sell.isEmpty() || buy.get().price() < sell.get().price()) {
                break;                                              // một phía trống, hoặc không chéo giá
            }
            if (buy.get().userId().equals(sell.get().userId())) {
                // Đã chặn lúc đặt lệnh; chỉ còn xảy ra với dữ liệu cũ. Dừng thay vì tự khớp.
                log.warn("{}: lệnh mua #{} và bán #{} cùng một người, dừng khớp",
                    stock.getSymbol(), buy.get().orderId(), sell.get().orderId());
                break;
            }
            // ③ Thanh toán (cùng transaction). Rỗng = một lệnh vừa bị hủy chen ngang → vòng sau đọc lại sổ
            settlementService.settle(buy.get(), sell.get()).ifPresent(trades::add);
        }
        return trades;
    }   // COMMIT tất cả các lần khớp, nhả khóa mã cổ phiếu

    private static Optional<BookEntry> first(List<BookEntry> list) {
        return list.stream().findFirst();
    }
}
