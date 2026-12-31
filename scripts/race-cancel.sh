#!/usr/bin/env bash
# Đặt 1 lệnh mua 10 triệu cho binh, rồi bắn N request HỦY lệnh đó cùng lúc.
# Đúng: chỉ 1 lần hủy thành công, tiền hoàn đúng 1 lần → số dư về lại 50 triệu.
#   bash scripts/race-cancel.sh [N] [URL gốc]
N=${1:-5}
BASE=${2:-http://localhost:8080}
# Tuần 4: phải đăng nhập lấy token trước, rồi gửi kèm header Authorization
TOKEN=$(curl -s -X POST "$BASE/api/auth/login" -H "Content-Type: application/json"         -d '{"username":"binh","password":"matkhau123"}' | grep -o '"accessToken":"[^"]*"' | cut -d'"' -f4)
psql() { docker exec stock-postgres psql -U stock -d stock -tA -c "$1"; }

psql "DELETE FROM orders WHERE user_id = (SELECT id FROM users WHERE username='binh') AND price = 10000000;" > /dev/null
psql "UPDATE users SET balance = 50000000 WHERE username = 'binh';" > /dev/null

ID=$(curl -s -H "Authorization: Bearer $TOKEN" -X POST "$BASE/api/me/orders" -H "Content-Type: application/json" -H "Idempotency-Key: cancel-test-$RANDOM-$RANDOM" \
     -d '{"symbol":"FPT","side":"BUY","quantity":1,"price":10000000}' | grep -o '"id":[0-9]*' | head -1 | cut -d: -f2)
echo "Đặt lệnh #$ID (10 triệu). Số dư sau khi đặt: $(psql "SELECT balance FROM users WHERE username='binh';")"
echo "Bắn $N request hủy lệnh #$ID cùng lúc..."

for i in $(seq 1 "$N"); do
  curl -s -o /dev/null -w "%{http_code}\n" -H "Authorization: Bearer $TOKEN" -X POST "$BASE/api/me/orders/$ID/cancel" &
done > /tmp/cancel-codes.txt
wait

echo "Mã HTTP trả về:"; sort /tmp/cancel-codes.txt | uniq -c | sed 's/^/  /'
balance=$(psql "SELECT balance FROM users WHERE username='binh';")
echo "Số dư cuối: $balance"
ok=$(grep -c "^200$" /tmp/cancel-codes.txt)
if [ "$balance" -eq 50000000 ] && [ "$ok" -eq 1 ]; then echo "✅ ĐÚNG: đúng 1 lần hủy thành công, hoàn tiền 1 lần"
elif [ "$ok" -gt 1 ]; then echo "❌ SAI: $ok request cùng báo hủy thành công cho 1 lệnh (số dư $balance chỉ đúng do may mắn)"
else echo "❌ SAI: hoàn tiền $(( (balance - 40000000) / 10000000 )) lần → binh lời $(( (balance - 50000000) / 1000000 )) triệu"; fi
