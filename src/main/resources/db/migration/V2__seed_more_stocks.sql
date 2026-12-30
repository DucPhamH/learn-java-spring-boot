-- Thêm dữ liệu mẫu để thử phân trang và tìm kiếm
INSERT INTO stocks (symbol, price) VALUES
    ('ACB', 24500),
    ('BID', 47000),
    ('CTG', 35000),
    ('GAS', 72000),
    ('HPG', 26500),
    ('MBB', 23000),
    ('MSN', 68000),
    ('MWG', 61000),
    ('PLX', 39000),
    ('POW', 12500),
    ('SAB', 52000),
    ('SSI', 33000),
    ('STB', 31000),
    ('TCB', 24000),
    ('VCB', 92000),
    ('VHM', 41000),
    ('VIC', 44000),
    ('VJC', 98000),
    ('VPB', 19500)
ON CONFLICT (symbol) DO NOTHING;
