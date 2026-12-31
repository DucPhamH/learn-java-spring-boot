package com.example.stock.order;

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
}
