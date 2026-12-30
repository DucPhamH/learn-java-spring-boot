CREATE TABLE users (
    id         BIGSERIAL    PRIMARY KEY,
    username   VARCHAR(50)  NOT NULL UNIQUE,
    balance    BIGINT       NOT NULL CHECK (balance >= 0),   -- số dư ví tiền ảo (VND)
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE orders (
    id         BIGSERIAL    PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id),   -- khóa ngoại → users
    stock_id   BIGINT       NOT NULL REFERENCES stocks (id),  -- khóa ngoại → stocks
    side       VARCHAR(4)   NOT NULL CHECK (side IN ('BUY', 'SELL')),
    quantity   INT          NOT NULL CHECK (quantity > 0),
    price      BIGINT       NOT NULL CHECK (price > 0),
    status     VARCHAR(10)  NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Hay tìm lệnh theo user, nên đánh index cột này
CREATE INDEX idx_orders_user_id ON orders (user_id);

-- Dữ liệu mẫu
INSERT INTO users (username, balance) VALUES
    ('an',   100000000),
    ('binh',  50000000);

INSERT INTO orders (user_id, stock_id, side, quantity, price, status)
SELECT u.id, s.id, o.side, o.quantity, o.price, o.status
FROM (VALUES
    ('an',   'FPT', 'BUY',  100, 100000, 'FILLED'),
    ('an',   'VNM', 'BUY',  200,  60000, 'FILLED'),
    ('an',   'VCB', 'BUY',   50,  92000, 'PENDING'),
    ('an',   'FPT', 'SELL',  30, 105000, 'PENDING'),
    ('an',   'HPG', 'BUY',  500,  26500, 'CANCELLED'),
    ('binh', 'SSI', 'BUY',  300,  33000, 'FILLED'),
    ('binh', 'MWG', 'BUY',  100,  61000, 'PENDING')
) AS o (username, symbol, side, quantity, price, status)
JOIN users  u ON u.username = o.username
JOIN stocks s ON s.symbol   = o.symbol;
