-- Tuần 6, Ngày 1: chuẩn bị cho khớp lệnh

-- Lệnh có thể khớp TỪNG PHẦN: đã khớp bao nhiêu cổ phiếu (0 → quantity)
ALTER TABLE orders ADD COLUMN filled_quantity INT NOT NULL DEFAULT 0;
ALTER TABLE orders ADD CONSTRAINT chk_orders_filled
    CHECK (filled_quantity >= 0 AND filled_quantity <= quantity);

-- 'PARTIALLY_FILLED' dài 16 ký tự, cột status cũ chỉ có 10 → nới rộng
ALTER TABLE orders ALTER COLUMN status TYPE VARCHAR(20);
ALTER TABLE orders ADD CONSTRAINT chk_orders_status
    CHECK (status IN ('PENDING', 'PARTIALLY_FILLED', 'FILLED', 'CANCELLED'));

-- Mỗi lần khớp sinh MỘT dòng giao dịch (một lệnh có thể nằm trong nhiều trade)
CREATE TABLE trades (
    id            BIGSERIAL   PRIMARY KEY,
    stock_id      BIGINT      NOT NULL REFERENCES stocks (id),
    buy_order_id  BIGINT      NOT NULL REFERENCES orders (id),
    sell_order_id BIGINT      NOT NULL REFERENCES orders (id),
    price         BIGINT      NOT NULL CHECK (price > 0),       -- giá khớp
    quantity      INT         NOT NULL CHECK (quantity > 0),    -- khối lượng khớp
    executed_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_trades_stock_time ON trades (stock_id, executed_at DESC);   -- "giao dịch gần nhất của FPT"

-- Sổ lệnh: tìm lệnh đối ứng tốt nhất theo mã, phía, trạng thái, giá, thời gian
CREATE INDEX idx_orders_book ON orders (stock_id, side, status, price, created_at);
