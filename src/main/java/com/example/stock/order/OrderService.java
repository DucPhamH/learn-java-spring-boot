package com.example.stock.order;

import com.example.stock.common.PageResponse;
import com.example.stock.stock.Stock;
import com.example.stock.stock.StockRepository;
import com.example.stock.stock.exception.StockNotFoundException;
import com.example.stock.order.dto.OrderResponse;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;
import com.example.stock.order.exception.OrderNotFoundException;
import com.example.stock.user.User;
import com.example.stock.user.UserRepository;
import com.example.stock.user.exception.UserNotFoundException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final StockRepository stockRepository;

    public OrderService(OrderRepository orderRepository,
                        UserRepository userRepository,
                        StockRepository stockRepository) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.stockRepository = stockRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> findByUser(String username, Pageable pageable) {
        getUserOrThrow(username);
        var page = orderRepository.findByUser_Username(username, pageable);
        // OrderResponse.from gọi order.getStock() → phải nằm TRONG transaction
        return PageResponse.from(page, OrderResponse::from);
    }

    /**
     * Đặt lệnh. Với lệnh MUA: trừ tiền ví + tạo lệnh phải CÙNG thành công hoặc CÙNG hủy.
     * Bất kỳ bước nào ném exception → @Transactional ROLLBACK toàn bộ, tiền không bị mất.
     */
    @Transactional
    public PlaceOrderResponse placeOrder(String username, PlaceOrderRequest req) {
        User user = getUserOrThrow(username);                                    // ① SELECT user
        Stock stock = stockRepository.findBySymbol(req.symbol().toUpperCase())   // ② SELECT stock
            .orElseThrow(() -> new StockNotFoundException(req.symbol()));

        Order order = new Order(user, stock, req.side(), req.quantity(), req.price());

        if (req.side() == OrderSide.BUY) {
            user.withdraw(order.totalAmount());                                  // ③ trừ tiền (trong bộ nhớ)
        }        // (Lệnh BÁN: chưa kiểm tra số cổ phiếu đang có — để dành cho bài sau)

        orderRepository.save(order);                                             // ④ INSERT order

        log.info("{} đặt lệnh {} {} {} x {} = {}, số dư còn {}",
            username, req.side(), stock.getSymbol(), req.quantity(), req.price(),
            order.totalAmount(), user.getBalance());

        return new PlaceOrderResponse(OrderResponse.from(order), user.getBalance());
    }   // ⑤ hết hàm → COMMIT: Hibernate tự UPDATE số dư (dirty checking) + INSERT lệnh

    /** Hủy lệnh đang chờ. Lệnh MUA bị hủy thì hoàn tiền vào ví — cũng trong 1 transaction. */
    @Transactional
    public PlaceOrderResponse cancelOrder(String username, Long orderId) {
        Order order = orderRepository.findById(orderId)
            .filter(o -> o.getUser().getUsername().equals(username))   // chỉ hủy được lệnh của chính mình
            .orElseThrow(() -> new OrderNotFoundException(orderId));

        order.cancel();                                                // PENDING → CANCELLED (không phải PENDING thì lỗi)
        if (order.getSide() == OrderSide.BUY) {
            order.getUser().deposit(order.totalAmount());              // hoàn tiền
        }
        return new PlaceOrderResponse(OrderResponse.from(order), order.getUser().getBalance());
    }

    private User getUserOrThrow(String username) {
        return userRepository.findByUsername(username)
            .orElseThrow(() -> new UserNotFoundException(username));
    }
}
