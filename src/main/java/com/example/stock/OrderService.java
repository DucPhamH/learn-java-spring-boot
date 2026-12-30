package com.example.stock;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;

    public OrderService(OrderRepository orderRepository, UserRepository userRepository) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> findByUser(String username, Pageable pageable) {
        if (userRepository.findByUsername(username).isEmpty()) {
            throw new UserNotFoundException(username);
        }
        var page = orderRepository.findByUser_Username(username, pageable);
        // OrderResponse.from gọi order.getStock() → phải nằm TRONG transaction
        return PageResponse.from(page, OrderResponse::from);
    }
}
