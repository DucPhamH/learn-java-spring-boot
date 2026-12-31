-- Cột version cho optimistic lock: mỗi lần dòng user bị sửa, Hibernate tự tăng version lên 1
ALTER TABLE users ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
