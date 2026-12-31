package com.example.stock.user;

import com.example.stock.user.exception.InsufficientBalanceException;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    // Số dư ví tiền ảo (VND)
    @Column(nullable = false)
    private long balance;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // Optimistic lock: Hibernate tự tăng số này mỗi lần dòng bị sửa,
    // và chỉ ghi khi version trong DB vẫn bằng lúc đọc lên
    @Version
    private long version;

    // Mật khẩu đã băm bằng BCrypt (dạng $2a$10$...). Không bao giờ lưu mật khẩu gốc.
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    // Lưu dạng chữ "USER"/"ADMIN" (bài học EnumType.STRING từ OrderSide)
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    protected User() {
    }

    public User(String username, long balance, String passwordHash, Role role) {
        this.username = username;
        this.balance = balance;
        this.passwordHash = passwordHash;
        this.role = role;
        this.createdAt = Instant.now();
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    // Trừ tiền ví. Không đủ tiền thì ném lỗi, số dư giữ nguyên
    public void withdraw(long amount) {
        if (amount > balance) {
            throw new InsufficientBalanceException(balance, amount);
        }
        this.balance -= amount;
    }

    // Hoàn tiền vào ví (khi hủy lệnh mua)
    public void deposit(long amount) {
        this.balance += amount;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public long getBalance() {
        return balance;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
