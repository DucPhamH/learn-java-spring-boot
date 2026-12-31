#!/usr/bin/env bash
# Đăng nhập lấy 1 refresh token, rồi bắn N request /api/auth/refresh CÙNG token đó, cùng lúc.
# Đúng về bảo mật: chỉ 1 request được cấp token mới (nhờ khóa dòng), các request còn lại 401.
#   bash scripts/race-refresh.sh [N] [URL gốc]
N=${1:-5}
BASE=${2:-http://localhost:8080}
psql() { docker exec stock-postgres psql -U stock -d stock -tA -c "$1"; }
psql "DELETE FROM refresh_tokens WHERE user_id = (SELECT id FROM users WHERE username='binh');" > /dev/null

# Refresh token nằm trong cookie HttpOnly "refresh_token" (Ngày 7) → đọc từ header Set-Cookie
RT=$(curl -s -i -X POST "$BASE/api/auth/login" -H "Content-Type: application/json" \
     -d '{"username":"binh","password":"matkhau123"}' | grep -i '^set-cookie: refresh_token=' | sed 's/^[^=]*=\([^;]*\).*/\1/' | tr -d '\r')
echo "Bắn $N request gia hạn cùng một refresh token, cùng lúc..."
for i in $(seq 1 "$N"); do
  curl -s -o /dev/null -w "%{http_code}\n" -X POST "$BASE/api/auth/refresh" \
       -H "Cookie: refresh_token=$RT" &
done > /tmp/refresh-codes.txt
wait
echo "Mã HTTP trả về:"; sort /tmp/refresh-codes.txt | uniq -c | sed 's/^/  /'
echo "Refresh token của binh trong DB: $(psql "SELECT count(*) FILTER (WHERE revoked_at IS NULL)||' còn dùng, '||count(*) FILTER (WHERE revoked_at IS NOT NULL)||' đã thu hồi' FROM refresh_tokens WHERE user_id=(SELECT id FROM users WHERE username='binh');")"
ok=$(grep -c '^200$' /tmp/refresh-codes.txt)
if [ "$ok" -le 1 ]; then echo "✅ ĐÚNG: không quá 1 request được cấp token mới"; else echo "❌ SAI: $ok request cùng được cấp token mới từ 1 token"; fi
