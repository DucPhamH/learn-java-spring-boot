package com.example.stock.order;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

    // ❌ Cách cũ (Ngày 4) — gây N+1: 1 câu lấy lệnh + 1 câu cho MỖI mã cổ phiếu
    // Page<Order> findByUser_Username(String username, Pageable pageable);

    // ✅ Cách 1: JOIN FETCH — tự viết JPQL, lấy lệnh VÀ mã cổ phiếu trong CÙNG 1 câu
    @Query(
        value = """
            SELECT o FROM Order o
            JOIN FETCH o.stock
            WHERE o.user.username = :username
            """,
        // Câu đếm tổng (cho phân trang) không cần lấy stock → viết riêng cho nhẹ
        countQuery = """
            SELECT COUNT(o) FROM Order o
            WHERE o.user.username = :username
            """)
    Page<Order> findByUsernameWithStock(@Param("username") String username, Pageable pageable);

    // ✅ Cách 2: @EntityGraph — giữ hàm theo tên, chỉ khai báo "lấy kèm stock"
    @EntityGraph(attributePaths = "stock")
    Page<Order> findByUser_Username(String username, Pageable pageable);

    // Tìm lệnh đã tạo bằng Idempotency-Key (lấy kèm stock để trả response)
    @EntityGraph(attributePaths = "stock")
    Optional<Order> findByUser_IdAndIdempotencyKey(Long userId, String idempotencyKey);

    // Đọc lệnh VÀ khóa dòng đó. Trên PostgreSQL, Hibernate sinh:
    //   SELECT ... FROM orders WHERE id = ? FOR NO KEY UPDATE
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    // ===== Sổ lệnh (Tuần 6, Ngày 3) =====
    // Trả về BookEntry (projection) chứ không phải entity: luôn đọc dữ liệu mới nhất từ DB.
    // Dùng index idx_orders_book (stock_id, side, status, price, created_at).

    /** Lệnh MUA tốt nhất: giá CAO nhất trước, cùng giá thì đặt TRƯỚC trước. Gọi với PageRequest.of(0, 1). */
    @Query("""
        SELECT new com.example.stock.order.BookEntry(o.id, o.user.id, o.price)
        FROM Order o
        WHERE o.stock.id = :stockId AND o.side = com.example.stock.order.OrderSide.BUY AND o.status IN :open
        ORDER BY o.price DESC, o.createdAt ASC, o.id ASC
        """)
    List<BookEntry> findBestBuys(@Param("stockId") Long stockId,
                                 @Param("open") Collection<OrderStatus> open, Pageable onlyFirst);

    /** Lệnh BÁN tốt nhất: giá THẤP nhất trước, cùng giá thì đặt TRƯỚC trước. */
    @Query("""
        SELECT new com.example.stock.order.BookEntry(o.id, o.user.id, o.price)
        FROM Order o
        WHERE o.stock.id = :stockId AND o.side = com.example.stock.order.OrderSide.SELL AND o.status IN :open
        ORDER BY o.price ASC, o.createdAt ASC, o.id ASC
        """)
    List<BookEntry> findBestSells(@Param("stockId") Long stockId,
                                  @Param("open") Collection<OrderStatus> open, Pageable onlyFirst);

    // ===== Bảng giá (Tuần 6, Ngày 7): gộp theo GIÁ, chỉ tính phần CHƯA khớp =====

    /** Các mức giá MUA, giá cao nhất trước. Gọi với PageRequest.of(0, 3) để lấy 3 mức tốt nhất. */
    @Query("""
        SELECT new com.example.stock.order.PriceLevel(o.price, SUM(o.quantity - o.filledQuantity))
        FROM Order o
        WHERE o.stock.id = :stockId AND o.side = com.example.stock.order.OrderSide.BUY AND o.status IN :open
        GROUP BY o.price
        ORDER BY o.price DESC
        """)
    List<PriceLevel> findBidLevels(@Param("stockId") Long stockId,
                                   @Param("open") Collection<OrderStatus> open, Pageable depth);

    /** Các mức giá BÁN, giá thấp nhất trước. */
    @Query("""
        SELECT new com.example.stock.order.PriceLevel(o.price, SUM(o.quantity - o.filledQuantity))
        FROM Order o
        WHERE o.stock.id = :stockId AND o.side = com.example.stock.order.OrderSide.SELL AND o.status IN :open
        GROUP BY o.price
        ORDER BY o.price ASC
        """)
    List<PriceLevel> findAskLevels(@Param("stockId") Long stockId,
                                   @Param("open") Collection<OrderStatus> open, Pageable depth);

    /** User này có lệnh BÁN đang mở với giá ≤ giá mua mới không? (có → lệnh mua mới sẽ tự khớp với chính mình) */
    @Query("""
        SELECT COUNT(o) > 0 FROM Order o
        WHERE o.user.id = :userId AND o.stock.id = :stockId AND o.status IN :open
          AND o.side = com.example.stock.order.OrderSide.SELL AND o.price <= :price
        """)
    boolean existsOwnSellAtOrBelow(@Param("userId") Long userId, @Param("stockId") Long stockId,
                                   @Param("price") long price, @Param("open") Collection<OrderStatus> open);

    /** User này có lệnh MUA đang mở với giá ≥ giá bán mới không? */
    @Query("""
        SELECT COUNT(o) > 0 FROM Order o
        WHERE o.user.id = :userId AND o.stock.id = :stockId AND o.status IN :open
          AND o.side = com.example.stock.order.OrderSide.BUY AND o.price >= :price
        """)
    boolean existsOwnBuyAtOrAbove(@Param("userId") Long userId, @Param("stockId") Long stockId,
                                  @Param("price") long price, @Param("open") Collection<OrderStatus> open);
}
