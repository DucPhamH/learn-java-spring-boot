#!/usr/bin/env bash
# Bắn N lệnh mua song song vào ví của binh, rồi in kết quả.
#   bash scripts/race.sh [N] [URL gốc]
#   ví dụ: bash scripts/race.sh 10
#          bash scripts/race.sh 10 http://localhost:8091
N=${1:-10}
BASE=${2:-http://localhost:8080}
# Tuần 4: phải đăng nhập lấy token trước, rồi gửi kèm header Authorization
TOKEN=$(curl -s -X POST "$BASE/api/auth/login" -H "Content-Type: application/json"         -d '{"username":"binh","password":"matkhau123"}' | grep -o '"accessToken":"[^"]*"' | cut -d'"' -f4)
URL="$BASE/api/me/orders"
BODY='{"symbol":"FPT","side":"BUY","quantity":1,"price":10000000}'   # mỗi lệnh = 10 triệu
psql() { docker exec stock-postgres psql -U stock -d stock -tA -c "$1"; }

# 1. Đưa ví binh về 50 triệu, xóa các lệnh FPT 10 triệu cũ của binh (dữ liệu test)
psql "DELETE FROM orders WHERE user_id = (SELECT id FROM users WHERE username='binh') AND price = 10000000;" > /dev/null
psql "UPDATE users SET balance = 50000000 WHERE username = 'binh';" > /dev/null
echo "Ví binh: 50.000.000 đ. Bắn $N lệnh mua, mỗi lệnh 10.000.000 đ → đúng ra chỉ được 5 lệnh."
echo

# 2. Bắn N request cùng lúc (dấu & = chạy nền, không chờ nhau)
for i in $(seq 1 "$N"); do
  curl -s -o /dev/null -w "%{http_code}\n" -H "Idempotency-Key: $(cat /proc/sys/kernel/random/uuid 2>/dev/null || echo k-$RANDOM-$i)" -H "Authorization: Bearer $TOKEN" -X POST "$URL" \
       -H "Content-Type: application/json" -d "$BODY" &
done > /tmp/race-codes.txt
wait

# 3. Kết quả
echo "Mã HTTP trả về:"
sort /tmp/race-codes.txt | uniq -c | sed 's/^/  /'
ok=$(grep -c '^201$' /tmp/race-codes.txt)
balance=$(psql "SELECT balance FROM users WHERE username='binh';")
orders=$(psql "SELECT count(*) FROM orders o JOIN users u ON u.id=o.user_id WHERE u.username='binh' AND o.price=10000000;")
echo
echo "Số lệnh tạo trong DB : $orders  (tổng giá trị $((orders * 10)) triệu)"
echo "Số dư còn lại        : $balance"
echo "Số tiền thực bị trừ  : $(( (50000000 - balance) / 1000000 )) triệu"
if [ "$orders" -le 5 ] && [ "$balance" -eq $(( 50000000 - orders * 10000000 )) ]; then
  echo "✅ ĐÚNG"
else
  echo "❌ SAI: $orders lệnh (= $((orders * 10)) triệu) nhưng chỉ bị trừ $(( (50000000 - balance) / 1000000 )) triệu"
fi
