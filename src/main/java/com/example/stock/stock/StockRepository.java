package com.example.stock.stock;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface StockRepository extends JpaRepository<Stock, Long> {

    // Spring tự sinh SQL từ tên hàm: SELECT ... FROM stocks WHERE symbol = ?
    Optional<Stock> findBySymbol(String symbol);

    /**
     * Khóa dòng mã cổ phiếu (Tuần 6, Ngày 3): mỗi lúc chỉ MỘT bộ khớp chạy cho một mã.
     * Bộ khớp khác của cùng mã phải chờ; mã khác vẫn khớp song song.
     * Chờ lâu hơn khóa ví (10 giây) vì khớp một mã có thể gồm nhiều lần thanh toán.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "10000"))
    @Query("SELECT s FROM Stock s WHERE s.symbol = :symbol")
    Optional<Stock> findBySymbolForUpdate(@Param("symbol") String symbol);

    // SELECT ... WHERE symbol = ? (chỉ trả về có hay không)
    boolean existsBySymbol(String symbol);

    // Tự viết câu truy vấn bằng JPQL (viết theo tên class/field Java, không phải tên bảng/cột).
    // Nếu dùng tên hàm thì phải đặt: findBySymbolStartingWithAndPriceGreaterThanEqual(...) — quá dài
    @Query("""
        SELECT s FROM Stock s
        WHERE s.symbol LIKE CONCAT(:keyword, '%')
          AND s.price >= :minPrice
        """)
    Page<Stock> search(@Param("keyword") String keyword,
                       @Param("minPrice") long minPrice,
                       Pageable pageable);
}
