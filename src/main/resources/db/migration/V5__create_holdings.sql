-- Danh mục cổ phiếu: mỗi user đang có bao nhiêu cổ phiếu của mỗi mã
CREATE TABLE holdings (
    id        BIGSERIAL PRIMARY KEY,
    user_id   BIGINT NOT NULL REFERENCES users (id),
    stock_id  BIGINT NOT NULL REFERENCES stocks (id),
    quantity  INT    NOT NULL CHECK (quantity >= 0),   -- số cổ phiếu CÓ THỂ BÁN
    version   BIGINT NOT NULL DEFAULT 0,               -- optimistic lock (lớp bảo vệ thêm)
    UNIQUE (user_id, stock_id)                         -- mỗi user chỉ có 1 dòng cho mỗi mã
);

-- Khớp với các lệnh FILLED trong V3: an đã mua 100 FPT, 200 VNM; binh đã mua 300 SSI
INSERT INTO holdings (user_id, stock_id, quantity)
SELECT u.id, s.id, h.quantity
FROM (VALUES ('an', 'FPT', 100), ('an', 'VNM', 200), ('binh', 'SSI', 300))
     AS h (username, symbol, quantity)
JOIN users  u ON u.username = h.username
JOIN stocks s ON s.symbol   = h.symbol;
