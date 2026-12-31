package com.example.stock.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.stock.support.TestcontainersConfig;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;

/**
 * SLICE TEST tầng DB: chỉ bật entity + repository + Flyway + PostgreSQL (Testcontainers).
 * Mỗi test tự chạy trong 1 transaction và ROLLBACK khi xong → không làm bẩn dữ liệu.
 *
 * Đếm số câu SQL bằng thống kê của Hibernate → tự động phát hiện lỗi N+1 (tuần 2, Ngày 5).
 */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)   // dùng PostgreSQL thật, không thay bằng DB trong bộ nhớ
@Import(TestcontainersConfig.class)
class OrderRepositoryTest {

    @Autowired OrderRepository orderRepository;
    @Autowired EntityManagerFactory entityManagerFactory;
    Statistics stats;

    @BeforeEach
    void setUp() {
        stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
    }

    @Test
    void findByUser_Username_loadsStocksInTheSameQuery() {
        var page = orderRepository.findByUser_Username("an", PageRequest.of(0, 10));
        page.forEach(o -> o.getStock().getSymbol());                // đụng vào stock của TỪNG lệnh

        assertThat(page.getContent()).isNotEmpty();
        assertThat(stats.getPrepareStatementCount())
            .as("@EntityGraph phải lấy kèm stock trong 1 câu SQL, không phải 1 + N")
            .isEqualTo(1);
    }

    @Test
    void findAll_withoutEntityGraph_causesNPlusOne() {
        // Đối chứng: findAll() KHÔNG có @EntityGraph → mỗi mã cổ phiếu khác nhau tốn thêm 1 câu
        var all = orderRepository.findAll();
        long distinctStocks = all.stream().map(o -> o.getStock().getSymbol()).distinct().count();

        assertThat(stats.getPrepareStatementCount()).isEqualTo(1 + distinctStocks);
    }
}
