package com.example.stock.user;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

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
}
