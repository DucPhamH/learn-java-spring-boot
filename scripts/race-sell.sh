#!/usr/bin/env bash
# Bắn N lệnh BÁN 20 FPT song song từ tài khoản an (đang có 100 FPT).
# Đúng: chỉ 5 lệnh được nhận, danh mục FPT còn 0.
#   bash scripts/race-sell.sh [N] [URL gốc]
N=${1:-10}
BASE=${2:-http://localhost:8080}
# Tuần 4: phải đăng nhập lấy token trước, rồi gửi kèm header Authorization
TOKEN=$(curl -s -X POST "$BASE/api/auth/login" -H "Content-Type: application/json"         -d '{"username":"an","password":"matkhau123"}' | grep -o '"accessToken":"[^"]*"' | cut -d'"' -f4)
MARK=99999   # giá đánh dấu để nhận ra lệnh test
psql() { docker exec stock-postgres psql -U stock -d stock -tA -c "$1"; }
FPT_HOLDING="(SELECT h.id FROM holdings h JOIN users u ON u.id=h.user_id JOIN stocks s ON s.id=h.stock_id WHERE u.username='an' AND s.symbol='FPT')"

psql "DELETE FROM orders WHERE user_id=(SELECT id FROM users WHERE username='an') AND price=$MARK;" > /dev/null
psql "UPDATE holdings SET quantity = 100 WHERE id = $FPT_HOLDING;" > /dev/null
echo "an có 100 FPT. Bắn $N lệnh bán, mỗi lệnh 20 FPT → đúng ra chỉ được 5 lệnh."

for i in $(seq 1 "$N"); do
  curl -s -o /dev/null -w "%{http_code}\n" -H "Idempotency-Key: $(cat /proc/sys/kernel/random/uuid 2>/dev/null || echo k-$RANDOM-$i)" -H "Authorization: Bearer $TOKEN" -X POST "$BASE/api/me/orders" \
       -H "Content-Type: application/json" -d "{\"symbol\":\"FPT\",\"side\":\"SELL\",\"quantity\":20,\"price\":$MARK}" &
done > /tmp/sell-codes.txt
wait

echo "Mã HTTP trả về:"; sort /tmp/sell-codes.txt | uniq -c | sed 's/^/  /'
orders=$(psql "SELECT count(*) FROM orders WHERE user_id=(SELECT id FROM users WHERE username='an') AND price=$MARK;")
left=$(psql "SELECT quantity FROM holdings WHERE id = $FPT_HOLDING;")
echo "Lệnh bán tạo ra: $orders (= $((orders * 20)) cổ phiếu) | FPT còn lại trong danh mục: $left"
if [ "$orders" -le 5 ] && [ "$left" -eq $((100 - orders * 20)) ]; then echo "✅ ĐÚNG"
else echo "❌ SAI: bán $((orders * 20)) cổ phiếu từ 100, danh mục còn $left"; fi
