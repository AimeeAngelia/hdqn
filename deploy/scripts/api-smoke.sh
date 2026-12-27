#!/usr/bin/env bash
set -euo pipefail

BASE="${1:-http://127.0.0.1}"
ADMIN_USER="${2:-admin}"
ADMIN_PASS="${3:-HdqnAdmin2026}"
COOKIE_JAR="$(mktemp)"
trap 'rm -f "$COOKIE_JAR"' EXIT

echo "1. 健康检查"
curl -fsS "$BASE/api/v1/health" | grep -q '"service":"hdqn-platform"'

echo "2. 未登录访问 /auth/me 应返回 401"
STATUS="$(curl -s -o /dev/null -w '%{http_code}' "$BASE/api/v1/auth/me")"
test "$STATUS" -eq 401

echo "3. 总系统管理员登录"
curl -fsS -c "$COOKIE_JAR" -X POST -H 'Content-Type: application/json' \
  -d "{\"username\":\"$ADMIN_USER\",\"password\":\"$ADMIN_PASS\"}" \
  "$BASE/api/v1/auth/login" | grep -q '"superAdmin":true'

echo "4. 验证平台总控与分级系统管理接口"
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/system/catalog" | grep -q '"ledger"'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/system/overview" | grep -q '"superAdmins"'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/system/users?scope=admin" | grep -q '"displayName"'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/system/dicts/departments" | grep -q '"code":0'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/system/dicts/planCategories" | grep -q '"code":0'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/system/logs?scope=admin" | grep -q '"pageSize"'

echo "5. 验证工作台账接口"
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/ledger/stats" | grep -q '"publishedCount"'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/ledger/articles" | grep -q '"laidOut"'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/ledger/plans" | grep -q '"summary"'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/ledger/events" | grep -q '"code":0'

echo "6. 验证设备管家接口"
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/equipment/dashboard" | grep -q '"pendingBorrows"'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/equipment/devices" | grep -q '"pageSize"'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/equipment/borrows" | grep -q '"pageSize"'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/equipment/repairs" | grep -q '"pageSize"'

echo "7. 验证团团周历接口"
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/system/dicts/committeeUnits" | grep -q '"code":0'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/system/dicts/colleges" | grep -q '"code":0'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/weekly/issues" | grep -q '"code":0'
curl -fsS -b "$COOKIE_JAR" "$BASE/api/v1/weekly/dashboard" | grep -q '"activeIssue"'

echo "8. 验证门户与 SPA 静态路由"
test "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/")" -eq 200
test "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/app/admin/overview")" -eq 200
test "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/app/ledger/dashboard")" -eq 200
test "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/app/equipment/devices")" -eq 200
test "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/app/weekly/activities")" -eq 200

echo "✅ 全部冒烟检查通过！"
