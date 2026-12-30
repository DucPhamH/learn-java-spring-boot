CREATE TABLE stocks (
    id         BIGSERIAL    PRIMARY KEY,
    symbol     VARCHAR(10)  NOT NULL UNIQUE,
    price      BIGINT       NOT NULL CHECK (price > 0),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO stocks (symbol, price) VALUES
    ('FPT', 100000),
    ('VNM', 60000);
