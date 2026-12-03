#!/usr/bin/env bash
# Сквозная демонстрация ЛР3 через API Gateway: JWT, роли, логика по текущему пользователю,
# ролевая бизнес-логика, SSE для сообщений и текстовые решения ДЗ.
# Требования: docker compose up -d --build уже выполнен, установлены curl и jq.
set -euo pipefail

GW=${GW:-http://localhost:8080}
PASSWORD=${DEMO_PASSWORD:-'Passw0rd!'}

step() { printf '\n\033[1;34m=== %s\033[0m\n' "$*"; }
code() { curl -s -o /dev/null -w '%{http_code}' "$@"; }

login() {
  curl -sf -X POST "$GW/api/auth/login" -H 'Content-Type: application/json' \
    -d "{\"username\":\"$1\",\"password\":\"$PASSWORD\"}" | jq -r .accessToken
}

step "1. Вход: логин/пароль -> JWT (пароли в БД — только BCrypt)"
ADMIN=$(login admin)            # SUPERVISOR, userId=1
TEACHER=$(login ivanova)        # TEACHER, userId=2, ведёт математику в 7А и 7Б
STUDENT=$(login smirnov.a)      # STUDENT, userId=4, 7А
PARENT=$(login smirnova.e)      # PARENT,  userId=7, мать smirnov.a
OTHER_PARENT=$(login kuznetsov.p) # PARENT, userId=8, НЕ родитель smirnov.a
echo "payload токена учителя:"; echo "$TEACHER" | cut -d. -f2 | tr '_-' '/+' | base64 -d 2>/dev/null | jq . || true
echo "неверный пароль -> HTTP $(code -X POST "$GW/api/auth/login" -H 'Content-Type: application/json' -d '{"username":"admin","password":"wrong"}')"

step "2. Без токена -> 401, /internal/** снаружи закрыт даже с токеном -> 403"
echo "GET /api/users без токена          -> HTTP $(code "$GW/api/users")"
echo "GET /api/users с поддельным токеном -> HTTP $(code -H 'Authorization: Bearer abc.def.ghi' "$GW/api/users")"
echo "POST /internal/auth/verify (admin)  -> HTTP $(code -X POST -H "Authorization: Bearer $ADMIN" "$GW/internal/auth/verify")"

step "3. Создание пользователей — только SUPERVISOR; пароль в ответе не возвращается"
NEW_USER="demo$RANDOM"
BODY="{\"username\":\"$NEW_USER\",\"fullName\":\"Демо Пользователь\",\"email\":\"$NEW_USER@school.local\",\"role\":\"STUDENT\",\"password\":\"Secret123\"}"
echo "TEACHER создаёт пользователя -> HTTP $(code -X POST "$GW/api/users" -H "Authorization: Bearer $TEACHER" -H 'Content-Type: application/json' -d "$BODY")"
curl -s -X POST "$GW/api/users" -H "Authorization: Bearer $ADMIN" -H 'Content-Type: application/json' -d "$BODY" | jq .

step "4. Логика зависит от текущего пользователя: оценки ученика smirnov.a (userId=4)"
echo "сам ученик           -> HTTP $(code -H "Authorization: Bearer $STUDENT" "$GW/api/users/4/grades")"
echo "его мать (PARENT)    -> HTTP $(code -H "Authorization: Bearer $PARENT" "$GW/api/users/4/grades")"
echo "чужой родитель       -> HTTP $(code -H "Authorization: Bearer $OTHER_PARENT" "$GW/api/users/4/grades")"
echo "учитель его класса   -> HTTP $(code -H "Authorization: Bearer $TEACHER" "$GW/api/users/4/grades")"
echo "контакты родителей ученика 1 для учителя -> HTTP $(code -H "Authorization: Bearer $TEACHER" "$GW/api/students/1/parents")"
echo "те же контакты для ученика               -> HTTP $(code -H "Authorization: Bearer $STUDENT" "$GW/api/students/1/parents")"
echo "ДЗ, видимые ученику (только его класс):"
curl -s -H "Authorization: Bearer $STUDENT" "$GW/api/assignments" | jq '[.items[] | {id, className, title}]'

step "5. Подписка ученика на новые сообщения (SSE, без опроса inbox)"
SSE_LOG=$(mktemp)
curl -sN -H "Authorization: Bearer $STUDENT" "$GW/api/notifications/stream" > "$SSE_LOG" &
SSE_PID=$!
sleep 2

step "6. Учитель пишет ученику -> message-service сохраняет в БД и сразу отдаёт по SSE"
curl -s -X POST "$GW/api/messages" -H "Authorization: Bearer $TEACHER" \
  -H 'Content-Type: application/json' -d '{"recipientIds":[4],"subject":"Проверка","body":"Принеси тетрадь"}' | jq .
sleep 1
echo "Что пришло ученику по SSE:"; cat "$SSE_LOG"
kill "$SSE_PID" 2>/dev/null || true

step "7. Учитель создаёт новое ДЗ"
NEW_ASSIGNMENT=$(curl -s -X POST "$GW/api/assignments" -H "Authorization: Bearer $TEACHER" -H 'Content-Type: application/json' \
  -d "{\"classId\":1,\"subjectId\":1,\"title\":\"Дроби\",\"description\":\"№ 1-5\",\"dueDate\":\"$(date -v+7d +%F 2>/dev/null || date -d '+7 days' +%F)\"}")
echo "$NEW_ASSIGNMENT" | jq .
NEW_ASSIGNMENT_ID=$(echo "$NEW_ASSIGNMENT" | jq -r .id)
step "8. Ученик отправляет текстовое решение ДЗ (без файлового сервиса)"
curl -s -X POST "$GW/api/assignments/$NEW_ASSIGNMENT_ID/submissions" \
  -H "Authorization: Bearer $STUDENT" -H 'Content-Type: application/json' \
  -d '{"content":"1/2 + 1/3 = 5/6. Ответ: 5/6."}' | jq .

step "9. Учитель ставит оценку; чужой учитель получает 403"
curl -s -X POST "$GW/api/assignments/$NEW_ASSIGNMENT_ID/grade" -H "Authorization: Bearer $TEACHER" \
  -H 'Content-Type: application/json' -d '{"studentId":1,"grade":5}' | jq .
echo "чужой учитель (petrov) -> HTTP $(code -X POST "$GW/api/assignments/$NEW_ASSIGNMENT_ID/grade" \
  -H "Authorization: Bearer $(login petrov)" -H 'Content-Type: application/json' -d '{"studentId":1,"grade":2}')"

step "10. Входящие ученика: сообщение лежит в БД"
curl -s -H "Authorization: Bearer $STUDENT" "$GW/api/messages/inbox?size=5" | jq '[.[] | {type, subject, body}]'
