-- Mật khẩu (dạng băm BCrypt, KHÔNG BAO GIỜ lưu bản gốc) và vai trò cho mỗi user
ALTER TABLE users ADD COLUMN password_hash VARCHAR(100);
ALTER TABLE users ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'USER'
    CHECK (role IN ('USER', 'ADMIN'));

-- pgcrypto tính BCrypt ngay trong PostgreSQL, ra chuỗi dạng $2a$10$... mà Spring đọc được.
-- ⚠️ Mật khẩu mẫu CHỈ dùng trên máy dev. Dự án thật không để mật khẩu trong migration.
CREATE EXTENSION IF NOT EXISTS pgcrypto;
UPDATE users SET password_hash = crypt('matkhau123', gen_salt('bf', 10));

INSERT INTO users (username, balance, password_hash, role)
VALUES ('admin', 0, crypt('admin12345', gen_salt('bf', 10)), 'ADMIN');

ALTER TABLE users ALTER COLUMN password_hash SET NOT NULL;
