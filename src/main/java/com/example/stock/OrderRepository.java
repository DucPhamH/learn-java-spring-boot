package com.example.stock;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {

    // "User_Username": đi theo quan hệ order.user rồi lấy field username
    // → SELECT o.* FROM orders o JOIN users u ON u.id = o.user_id WHERE u.username = ?
    Page<Order> findByUser_Username(String username, Pageable pageable);
}
