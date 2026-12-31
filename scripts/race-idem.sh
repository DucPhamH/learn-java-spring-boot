#!/usr/bin/env bash
# Bắn N request đặt lệnh GIỐNG HỆT NHAU, CÙNG một Idempotency-Key, cùng lúc.
# Đúng: chỉ 1 lệnh được tạo (1×201, còn lại 200 = trả lại lệnh cũ), tiền trừ đúng 1 lần.
#   bash scripts/race-idem.sh [N] [URL gốc]
N=${1:-10}
BASE=${2:-http://localhost:8080}
# Tuần 4: phải đăng nhập lấy token trước, rồi gửi kèm header Authorization
TOKEN=$(curl -s -X POST "$BASE/api/auth/login" -H "Content-Type: application/json"         -d '{"username":"binh","password":"matkhau123"}' | grep -o '"accessToken":"[^"]*"' | cut -d'"' -f4)
KEY="idem-test-$RANDOM-$RANDOM"
psql() { docker exec stock-postgres psql -U stock -d stock -tA -c "$1"; }

psql "DELETE FROM orders WHERE user_id = (SELECT id FROM users WHERE username='binh') AND price = 10000000;" > /dev/null
psql "UPDATE users SET balance = 50000000 WHERE username = 'binh';" > /dev/null
echo "Ví binh 50 triệu. Bắn $N request giống hệt nhau, cùng Idempotency-Key: $KEY"

for i in $(seq 1 "$N"); do
  curl -s -o /dev/null -w "%{http_code}\n" -H "Authorization: Bearer $TOKEN" -X POST "$BASE/api/me/orders" \
       -H "Content-Type: application/json" -H "Idempotency-Key: $KEY" \
       -d '{"symbol":"FPT","side":"BUY","quantity":1,"price":10000000}' &
done > /tmp/idem-codes.txt
wait

echo "Mã HTTP trả về:"; sort /tmp/idem-codes.txt | uniq -c | sed 's/^/  /'
orders=$(psql "SELECT count(*) FROM orders o JOIN users u ON u.id=o.user_id WHERE u.username='binh' AND o.price=10000000;")
balance=$(psql "SELECT balance FROM users WHERE username='binh';")
echo "Lệnh tạo ra: $orders | Số dư: $balance"
if [ "$orders" -eq 1 ] && [ "$balance" -eq 40000000 ]; then echo "✅ ĐÚNG: 1 lệnh, trừ tiền 1 lần"
else echo "❌ SAI: $orders lệnh, số dư $balance"; fi
