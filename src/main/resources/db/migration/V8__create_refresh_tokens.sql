-- Refresh token: chuỗi ngẫu nhiên dài hạn (7 ngày) dùng để xin access token mới.
-- Chỉ lưu BẢN BĂM SHA-256, không lưu token gốc (lộ DB cũng không dùng được token).
CREATE TABLE refresh_tokens (
    id          BIGSERIAL   PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES users (id),
    token_hash  VARCHAR(64) NOT NULL UNIQUE,      -- SHA-256 dạng hex = 64 ký tự
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,                       -- NULL = còn dùng được; có giá trị = đã thu hồi
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
