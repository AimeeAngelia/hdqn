#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
echo "==> 1/3 构建统一前端（门户 + 工作台 Vite MPA）"
cd "$ROOT/frontend"
if [ -f package-lock.json ]; then npm ci; else npm install; fi
npm run typecheck
npm run lint
npm run build

echo "==> 2/3 将前端产物嵌入 Spring Boot static/"
STATIC_DIR="$ROOT/backend/src/main/resources/static"
rm -rf "$STATIC_DIR/app" "$STATIC_DIR/assets" "$STATIC_DIR/fonts" "$STATIC_DIR/index.html"
mkdir -p "$STATIC_DIR"
cp -r "$ROOT/frontend/dist/"* "$STATIC_DIR/"

echo "==> 3/3 编译与打包后端 (hdqn-platform.jar)"
cd "$ROOT/backend"
MVN_CMD="mvn"
if [ -x "./mvnw" ]; then
  MVN_CMD="./mvnw"
fi
"$MVN_CMD" -B test
"$MVN_CMD" -B -DskipTests package

echo "✅ 一体化打包完成：$ROOT/backend/target/hdqn-platform.jar"
