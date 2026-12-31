-- Tuần 6: dọn 3 lệnh mẫu PENDING tạo bằng INSERT trong V3.
--
-- Vấn đề: chúng được chèn thẳng vào bảng, KHÔNG đi qua placeOrder, nên tiền / cổ phiếu
-- chưa bao giờ bị giữ:
--   an   MUA 50 VCB  giá 92.000   → ví an chưa bị trừ 4.600.000
--   binh MUA 100 MWG giá 61.000   → ví binh chưa bị trừ 6.100.000
--   an   BÁN 30 FPT  giá 105.000  → V5 vẫn cho an đủ 100 FPT trong danh mục (không trừ 30)
-- Từ khi có khớp lệnh (Ngày 3), nếu chúng khớp thì hệ thống chuyển đi tiền/cổ phiếu chưa từng giữ
-- → tự sinh ra tiền. Hủy qua API cũng sai: cancelOrder sẽ "hoàn lại" thứ chưa từng bị giữ.
--
-- Cách sửa: chuyển sang CANCELLED và KHÔNG hoàn gì (vì không có gì để hoàn).
-- Chỉ nhắm đúng 3 lệnh mẫu: không có idempotency_key (lệnh qua API luôn có) + khớp nội dung V3.
UPDATE orders o
SET status = 'CANCELLED'
FROM users u, stocks s,
     (VALUES ('an',   'VCB', 'BUY',   50,  92000),
             ('binh', 'MWG', 'BUY',  100,  61000),
             ('an',   'FPT', 'SELL',  30, 105000)) AS seed (username, symbol, side, quantity, price)
WHERE o.user_id = u.id AND u.username = seed.username
  AND o.stock_id = s.id AND s.symbol = seed.symbol
  AND o.side = seed.side AND o.quantity = seed.quantity AND o.price = seed.price
  AND o.idempotency_key IS NULL
  AND o.status = 'PENDING'
  AND o.filled_quantity = 0;
