package com.example.stock.order;

import com.example.stock.common.PageResponse;
import com.example.stock.holding.Holding;
import com.example.stock.holding.HoldingRepository;
import com.example.stock.holding.exception.InsufficientSharesException;
import com.example.stock.orderbook.OrderBookChanged;
import com.example.stock.stock.Stock;
import com.example.stock.stock.StockRepository;
import com.example.stock.stock.exception.StockNotFoundException;
import com.example.stock.order.dto.OrderResponse;
import com.example.stock.order.dto.PlaceOrderRequest;
import com.example.stock.order.dto.PlaceOrderResponse;
import com.example.stock.order.exception.IdempotencyKeyReusedException;
import com.example.stock.order.exception.OrderNotFoundException;
import com.example.stock.order.exception.SelfTradeException;
import com.example.stock.user.User;
import com.example.stock.user.UserRepository;
import com.example.stock.user.exception.UserNotFoundException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * THỨ TỰ KHÓA (mọi hàm phải theo, để không bao giờ deadlock):
 *     stocks  →  users  →  orders  →  holdings      (mỗi bảng: id tăng dần)
 * Chỉ bộ khớp (MatchingService) khóa stocks; đặt / hủy lệnh bắt đầu từ users.
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final StockRepository stockRepository;
    private final HoldingRepository holdingRepository;
    private final ApplicationEventPublisher events;

    public OrderService(OrderRepository orderRepository,
                        UserRepository userRepository,
                        StockRepository stockRepository,
                        HoldingRepository holdingRepository,
                        ApplicationEventPublisher events) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.stockRepository = stockRepository;
        this.holdingRepository = holdingRepository;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> findByUser(String username, Pageable pageable) {
        getUserOrThrow(username);
        var page = orderRepository.findByUser_Username(username, pageable);
        // OrderResponse.from gọi order.getStock() → phải nằm TRONG transaction
        return PageResponse.from(page, OrderResponse::from);
    }

    /**
     * Đặt lệnh, tất cả trong 1 transaction:
     *  - MUA: trừ tiền ví
     *  - BÁN: giữ lại cổ phiếu trong danh mục (không đủ thì lỗi 422)
     * Bất kỳ bước nào ném exception → ROLLBACK toàn bộ.
     */
    @Transactional
    public PlaceOrderResponse placeOrder(String username, String idempotencyKey, PlaceOrderRequest req) {
        User user = lockUserOrThrow(username);                                   // ① khóa users

        // ①b Đã có lệnh với key này chưa? Kiểm tra SAU KHI khóa ví → hai request cùng key
        //     của cùng một người phải xếp hàng, request sau chắc chắn thấy lệnh request trước vừa tạo.
        var existing = orderRepository.findByUser_IdAndIdempotencyKey(user.getId(), idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), idempotencyKey, req, user);
        }

        Stock stock = stockRepository.findBySymbol(req.symbol().toUpperCase())   // ② đọc mã (không cần khóa)
            .orElseThrow(() -> new StockNotFoundException(req.symbol()));

        rejectSelfTrade(user, stock, req);                                       // ②b lệnh mới không được khớp với lệnh của chính mình

        Order order = new Order(user, stock, req.side(), req.quantity(), req.price(), idempotencyKey);

        if (req.side() == OrderSide.BUY) {
            user.withdraw(order.totalAmount());                                  // ③ MUA: trừ tiền
        } else {
            lockHoldingOrThrow(user, stock, req.quantity())                      // ③ BÁN: khóa holdings
                .reserve(req.quantity());                                        //    rồi giữ lại cổ phiếu
        }

        orderRepository.save(order);                                             // ④ INSERT lệnh mới (không cần khóa)

        log.info("{} đặt lệnh {} {} {} x {} = {}, số dư còn {}",
            username, req.side(), stock.getSymbol(), req.quantity(), req.price(),
            order.totalAmount(), user.getBalance());

        return new PlaceOrderResponse(OrderResponse.from(order), user.getBalance(), false);
    }   // ⑤ COMMIT → Hibernate tự UPDATE users / holdings (dirty checking) + INSERT orders, trả mọi khóa

    /**
     * Hủy lệnh đang chờ:
     *  - MUA bị hủy: hoàn tiền vào ví
     *  - BÁN bị hủy: trả cổ phiếu về danh mục
     */
    @Transactional
    public PlaceOrderResponse cancelOrder(String username, Long orderId) {
        User user = lockUserOrThrow(username);                         // ① khóa users
        Order order = orderRepository.findByIdForUpdate(orderId)       // ② khóa orders, đọc trạng thái MỚI NHẤT
            .filter(o -> o.getUser().getId().equals(user.getId()))     // chỉ hủy được lệnh của chính mình
            .orElseThrow(() -> new OrderNotFoundException(orderId));

        order.cancel();                                                // PENDING/PARTIALLY_FILLED → CANCELLED (khác thì lỗi)
        // Chỉ hoàn phần CHƯA khớp; phần đã khớp là giao dịch đã xong, không đảo ngược
        if (order.getSide() == OrderSide.BUY) {
            user.deposit(order.remainingAmount());                     // hoàn tiền phần chưa khớp
        } else {
            lockHoldingOrThrow(user, order.getStock(), 0)              // ③ khóa holdings
                .release(order.remaining());                           //    trả cổ phiếu chưa khớp
        }
        events.publishEvent(new OrderBookChanged(order.getStock().getSymbol()));   // bảng giá bớt một lệnh
        return new PlaceOrderResponse(OrderResponse.from(order), user.getBalance(), false);
    }

    /** Đọc lại lệnh + số dư sau khi bộ khớp chạy (trạng thái có thể đã đổi thành FILLED / PARTIALLY_FILLED). */
    @Transactional(readOnly = true)
    public PlaceOrderResponse reload(String username, Long orderId) {
        User user = getUserOrThrow(username);
        Order order = orderRepository.findById(orderId)
            .filter(o -> o.getUser().getId().equals(user.getId()))
            .orElseThrow(() -> new OrderNotFoundException(orderId));
        return new PlaceOrderResponse(OrderResponse.from(order), user.getBalance(), false);
    }

    /**
     * Chặn tự khớp (self-trade): an đang có lệnh BÁN FPT giá 100.000 mà lại đặt MUA FPT giá ≥ 100.000
     * → hai lệnh của an sẽ khớp với nhau, tạo khối lượng giao dịch giả. Kiểm tra SAU KHI khóa ví,
     * nên hai lệnh của cùng một người không thể cùng lọt qua.
     */
    private void rejectSelfTrade(User user, Stock stock, PlaceOrderRequest req) {
        boolean wouldCross = req.side() == OrderSide.BUY
            ? orderRepository.existsOwnSellAtOrBelow(user.getId(), stock.getId(), req.price(), OrderStatus.OPEN)
            : orderRepository.existsOwnBuyAtOrAbove(user.getId(), stock.getId(), req.price(), OrderStatus.OPEN);
        if (wouldCross) {
            throw new SelfTradeException(stock.getSymbol());
        }
    }

    /** Tìm lệnh đã tạo bằng key (dùng khi DB báo trùng key — xem OrderPlacementService). */
    @Transactional(readOnly = true)
    public PlaceOrderResponse findReplay(String username, String idempotencyKey, PlaceOrderRequest req) {
        User user = getUserOrThrow(username);
        Order order = orderRepository.findByUser_IdAndIdempotencyKey(user.getId(), idempotencyKey)
            .orElseThrow(() -> new IllegalStateException("Không tìm thấy lệnh với key " + idempotencyKey));
        return replay(order, idempotencyKey, req, user);
    }

    /** Trả lại lệnh cũ cho request gửi lặp. Cùng key nhưng khác nội dung → 422. */
    private PlaceOrderResponse replay(Order order, String key, PlaceOrderRequest req, User user) {
        if (!order.sameRequestAs(req.symbol(), req.side(), req.quantity(), req.price())) {
            throw new IdempotencyKeyReusedException(key);
        }
        log.info("{} gửi lặp Idempotency-Key {} → trả lại lệnh #{}", user.getUsername(), key, order.getId());
        return new PlaceOrderResponse(OrderResponse.from(order), user.getBalance(), true);
    }

    private User getUserOrThrow(String username) {
        return userRepository.findByUsername(username)
            .orElseThrow(() -> new UserNotFoundException(username));
    }

    private User lockUserOrThrow(String username) {
        return userRepository.findByUsernameForUpdate(username)
            .orElseThrow(() -> new UserNotFoundException(username));
    }

    /** Khóa dòng danh mục của user cho mã này. Chưa từng có mã này → coi như có 0 cổ phiếu. */
    private Holding lockHoldingOrThrow(User user, Stock stock, int wanted) {
        return holdingRepository.findForUpdate(user.getId(), stock.getId())
            .orElseThrow(() -> new InsufficientSharesException(stock.getSymbol(), 0, wanted));
    }
}
