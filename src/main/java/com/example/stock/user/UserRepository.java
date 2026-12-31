package com.example.stock.user;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    /**
     * Đọc user VÀ khóa dòng đó. Trên PostgreSQL, Hibernate sinh:
     *   SELECT ... FROM users WHERE username = ? FOR NO KEY UPDATE
     * Request khác muốn khóa cùng dòng phải CHỜ đến khi transaction này COMMIT/ROLLBACK.
     * Chờ quá 3 giây thì bỏ cuộc (PessimisticLockingFailureException → 409).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("SELECT u FROM User u WHERE u.username = :username")
    Optional<User> findByUsernameForUpdate(@Param("username") String username);

    // Khóa user theo id (khớp lệnh khóa ví của CẢ người mua và người bán, theo id tăng dần)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    /**
     * Cách 3 (Ngày 4, để tham khảo — code chính đang dùng pessimistic lock):
     * trừ tiền bằng MỘT câu UPDATE có điều kiện, DB tự đảm bảo không ai chen ngang.
     *   UPDATE users SET balance = balance - ?, version = version + 1
     *   WHERE id = ? AND balance >= ?
     * Trả về số dòng được cập nhật: 1 = trừ thành công, 0 = không đủ tiền.
     */
    @Modifying(clearAutomatically = true)
    @Query("""
        UPDATE User u
        SET u.balance = u.balance - :amount,
            u.version = u.version + 1
        WHERE u.id = :id AND u.balance >= :amount
        """)
    int withdrawIfEnough(@Param("id") Long id, @Param("amount") long amount);
}
