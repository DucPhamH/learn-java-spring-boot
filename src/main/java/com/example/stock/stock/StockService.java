package com.example.stock.stock;

import static com.example.stock.config.CacheConfig.STOCK;

import com.example.stock.common.PageResponse;
import com.example.stock.common.InvalidSortException;
import com.example.stock.stock.dto.StockResponse;
import com.example.stock.stock.exception.StockNotFoundException;
import com.example.stock.stock.exception.DuplicateStockException;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockService {

    private static final Logger log = LoggerFactory.getLogger(StockService.class);

    private final StockRepository repository;

    public StockService(StockRepository repository) {
        this.repository = repository;
    }

    // Chỉ cho client sắp xếp theo các field này
    private static final Set<String> SORTABLE = Set.of("symbol", "price");

    @Transactional(readOnly = true)
    public PageResponse<StockResponse> search(String keyword, long minPrice, Pageable pageable) {
        pageable.getSort().forEach(order -> {
            if (!SORTABLE.contains(order.getProperty())) {
                throw new InvalidSortException(order.getProperty());
            }
        });
        Page<Stock> page = repository.search(keyword.toUpperCase(), minPrice, pageable);
        return PageResponse.from(page, StockResponse::from);
    }

    // Tuần 7 – Ngày 2: có "stock::SSI" trong Redis → trả luôn, KHÔNG chạy hàm (không có câu SQL).
    // Chưa có → chạy hàm, đọc Postgres, rồi lưu kết quả vào Redis cho lần sau.
    @Cacheable(cacheNames = STOCK, key = "#symbol")
    @Transactional(readOnly = true)
    public StockResponse findBySymbol(String symbol) {
        return StockResponse.from(getOrThrow(symbol));
    }

    @Transactional
    public StockResponse create(String symbol, long price) {
        if (repository.existsBySymbol(symbol)) {
            throw new DuplicateStockException(symbol);
        }
        try {
            // saveAndFlush: gửi INSERT xuống DB ngay để bắt lỗi trùng tại đây
            Stock saved = repository.saveAndFlush(new Stock(symbol, price));
            log.debug("Đã tạo mã {} giá {}", symbol, price);
            return StockResponse.from(saved);
        } catch (DataIntegrityViolationException e) {
            // Hai request cùng tạo một mã: cả hai qua được existsBySymbol,
            // nhưng ràng buộc UNIQUE trong DB chỉ cho một request thắng
            throw new DuplicateStockException(symbol);
        }
    }

    // Giá đổi → xóa "stock::SSI" (sau COMMIT). Lần đọc sau sẽ lấy giá mới từ Postgres.
    @CacheEvict(cacheNames = STOCK, key = "#symbol")
    @Transactional
    public StockResponse updatePrice(String symbol, long price) {
        Stock stock = getOrThrow(symbol);
        stock.changePrice(price);
        // Không cần gọi save(): cuối transaction Hibernate thấy object đã đổi
        // và tự sinh câu UPDATE (dirty checking)
        return StockResponse.from(stock);
    }

    @CacheEvict(cacheNames = STOCK, key = "#symbol")
    @Transactional
    public void delete(String symbol) {
        repository.delete(getOrThrow(symbol));
    }

    private Stock getOrThrow(String symbol) {
        return repository.findBySymbol(symbol)
            .orElseThrow(() -> new StockNotFoundException(symbol));
    }
}
