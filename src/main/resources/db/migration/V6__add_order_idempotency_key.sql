-- Mã do client tạo cho MỖI lần đặt lệnh. Gửi lại cùng mã = cùng một lệnh, không tạo thêm.
ALTER TABLE orders ADD COLUMN idempotency_key VARCHAR(64);

-- Chốt chặn cuối: cùng một user không thể có 2 lệnh cùng mã.
-- (Các lệnh cũ có key = NULL; PostgreSQL coi các NULL là khác nhau nên không bị trùng.)
CREATE UNIQUE INDEX uq_orders_user_idempotency_key ON orders (user_id, idempotency_key);
