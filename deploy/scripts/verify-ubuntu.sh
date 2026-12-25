#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
echo "==> 1/4 前端类型检查、ESLint 与构建"
cd "$ROOT/frontend"
npm ci
npm run typecheck
npm run lint
npm run build

echo "==> 2/4 后端 JUnit 5 集成测试与打包"
cd "$ROOT/backend"
./mvnw -B test
./mvnw -B -DskipTests package

echo "==> 3/4 Docker Compose 构建并启动"
cd "$ROOT/deploy"
if [ ! -f .env ]; then
  cp .env.example .env
  RAND_SECRET="$(openssl rand -base64 32 | tr -d '\n')"
  sed -i "s|replace-with-random-secret-key|$RAND_SECRET|g" .env
fi
docker compose --env-file .env up -d --build
sleep 5

echo "==> 4/4 接口与路由冒烟验收"
# shellcheck disable=SC1091
source .env
bash "$ROOT/deploy/scripts/api-smoke.sh" "http://127.0.0.1:${HTTP_PORT:-80}" "admin" "${APP_PASSWORD:-HdqnAdmin2026}"

echo "✅ Ubuntu 22.04 全栈验证通过！"
