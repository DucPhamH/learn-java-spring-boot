package com.example.stock.holding;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface HoldingRepository extends JpaRepository<Holding, Long> {

    // Xem danh mục: lấy kèm stock để tránh N+1 (bài Ngày 5 tuần 2)
    @EntityGraph(attributePaths = "stock")
    List<Holding> findByUser_UsernameOrderByStock_SymbolAsc(String username);

    // Đọc dòng danh mục VÀ khóa lại, để hai lệnh bán cùng lúc không bán quá số đang có
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("SELECT h FROM Holding h WHERE h.user.id = :userId AND h.stock.id = :stockId")
    Optional<Holding> findForUpdate(@Param("userId") Long userId, @Param("stockId") Long stockId);
}
