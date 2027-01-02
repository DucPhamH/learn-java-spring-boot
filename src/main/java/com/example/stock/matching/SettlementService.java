package com.example.stock.matching;

import com.example.stock.holding.Holding;
import com.example.stock.holding.HoldingRepository;
import com.example.stock.order.BookEntry;
import com.example.stock.order.Order;
import com.example.stock.order.OrderRepository;
import com.example.stock.order.OrderSide;
import com.example.stock.stock.Stock;
import com.example.stock.trade.Trade;
import com.example.stock.trade.TradeRepository;
import com.example.stock.user.User;
import com.example.stock.user.UserRepository;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * THANH TOÁN một lần khớp giữa MỘT lệnh mua và MỘT lệnh bán (Tuần 6, Ngày 2).
 *
 * Tiền và cổ phiếu đã bị GIỮ từ lúc đặt lệnh (tuần 3), nên lúc khớp chỉ còn chuyển đi:
 *   - người mua: + cổ phiếu, + tiền hoàn chênh lệch (đặt giá cao hơn giá khớp)
 *   - người bán: + tiền bán
 *   - hai lệnh: fill(qty); bảng trades: + 1 dòng
 *
 * THỨ TỰ KHÓA:  (stocks — do MatchingService khóa trước)  →  users  →  orders  →  holdings,
 * trong mỗi bảng theo id TĂNG DẦN — bất kể ai là người mua, ai là người bán.
 */
@Service
public class SettlementService {

    private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final HoldingRepository holdingRepository;
    private final TradeRepository tradeRepository;
    private final ApplicationEventPublisher events;

    public SettlementService(UserRepository userRepository, OrderRepository orderRepository,
                             HoldingRepository holdingRepository, TradeRepository tradeRepository,
                             ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.holdingRepository = holdingRepository;
        this.tradeRepository = tradeRepository;
        this.events = events;
    }

    /**
     * Khớp lệnh mua và lệnh bán với khối lượng lớn nhất có thể.
     * @return trade vừa tạo; rỗng nếu một trong hai lệnh vừa bị hủy chen ngang (không còn mở).
     */
    @Transactional
    public Optional<Trade> settle(BookEntry buyEntry, BookEntry sellEntry) {
        if (buyEntry.userId().equals(sellEntry.userId())) {
            throw new IllegalStateException("Không khớp lệnh của cùng một người (self-trade)");
        }

        // ① Khóa VÍ của hai người, id nhỏ trước
        Map<Long, User> users = new HashMap<>();
        Stream.of(buyEntry.userId(), sellEntry.userId()).sorted()
            .forEach(id -> users.put(id, userRepository.findByIdForUpdate(id).orElseThrow()));

        // ② Khóa hai LỆNH, id nhỏ trước — và đọc trạng thái MỚI NHẤT (có thể vừa bị hủy)
        Map<Long, Order> orders = new HashMap<>();
        Stream.of(buyEntry.orderId(), sellEntry.orderId()).sorted()
            .forEach(id -> orders.put(id, orderRepository.findByIdForUpdate(id).orElseThrow()));
        Order buy = orders.get(buyEntry.orderId());
        Order sell = orders.get(sellEntry.orderId());

        if (!buy.getStatus().isOpen() || !sell.getStatus().isOpen()) {
            return Optional.empty();                                   // bị hủy trong lúc chờ khóa → bỏ qua
        }
        checkPair(buy, sell);

        // ③ Giá khớp = giá của lệnh NẰM SẴN trong sổ (đặt trước); khối lượng = phần còn lại nhỏ hơn
        Order resting = placedEarlier(buy, sell) ? buy : sell;
        long price = resting.getPrice();
        int qty = Math.min(buy.remaining(), sell.remaining());

        User buyer = users.get(buyEntry.userId());
        User seller = users.get(sellEntry.userId());
        Stock stock = buy.getStock();

        // ④ Khóa danh mục người mua; lần đầu mua mã này thì tạo dòng mới
        Holding buyerHolding = holdingRepository.findForUpdate(buyer.getId(), stock.getId())
            .orElseGet(() -> holdingRepository.save(new Holding(buyer, stock, 0)));

        // ⑤ Chuyển cổ phiếu + tiền
        buyerHolding.add(qty);                                         // cổ phiếu người bán đã bị giữ từ lúc đặt → chỉ cộng cho người mua
        seller.deposit(Math.multiplyExact((long) qty, price));         // người bán nhận tiền theo GIÁ KHỚP
        long refund = Math.multiplyExact((long) qty, buy.getPrice() - price);
        if (refund > 0) {
            buyer.deposit(refund);                                     // người mua đã bị giữ theo GIÁ ĐẶT → hoàn chênh lệch
        }

        // ⑥ Cập nhật hai lệnh, giá thị trường, ghi biên lai
        buy.fill(qty);
        sell.fill(qty);
        stock.changePrice(price);                                      // giá thị trường = giá khớp gần nhất
        Trade trade = tradeRepository.save(new Trade(stock, buy, sell, price, qty));

        // ⑦ Phát sự kiện "vừa khớp" (Ngày 5). Chưa gửi WebSocket ở đây: lúc này CHƯA COMMIT,
        //    vẫn có thể rollback. TradeBroadcaster sẽ gửi SAU KHI COMMIT thành công.
        events.publishEvent(new TradeExecuted(trade.getId(), stock.getSymbol(), price, qty,
            fillOf(buy, buyer), fillOf(sell, seller), trade.getExecutedAt()));

        log.info("KHỚP {} {} x {} | mua #{} ({}) ← bán #{} ({}) | hoàn {}",
            stock.getSymbol(), qty, price, buy.getId(), buyer.getUsername(),
            sell.getId(), seller.getUsername(), refund);
        return Optional.of(trade);
    }   // COMMIT: UPDATE users ×2, orders ×2, holdings, stocks + INSERT trades — tất cả hoặc không gì cả

    private static void checkPair(Order buy, Order sell) {
        if (buy.getSide() != OrderSide.BUY || sell.getSide() != OrderSide.SELL) {
            throw new IllegalArgumentException("Cần đúng một lệnh MUA và một lệnh BÁN");
        }
        if (!buy.getStock().getId().equals(sell.getStock().getId())) {
            throw new IllegalArgumentException("Hai lệnh khác mã cổ phiếu");
        }
        if (buy.getPrice() < sell.getPrice()) {
            throw new IllegalArgumentException("Giá mua " + buy.getPrice() + " < giá bán " + sell.getPrice() + ", không khớp được");
        }
    }

    private static TradeExecuted.OrderFill fillOf(Order o, User owner) {
        return new TradeExecuted.OrderFill(o.getId(), owner.getUsername(), o.getSide(),
            o.getQuantity(), o.getFilledQuantity(), o.getStatus());
    }

    /** Lệnh nào vào sổ trước? So thời điểm đặt, bằng nhau thì id nhỏ hơn là trước. */
    static boolean placedEarlier(Order a, Order b) {
        int byTime = a.getCreatedAt().compareTo(b.getCreatedAt());
        return byTime != 0 ? byTime < 0 : a.getId() < b.getId();
    }
}
