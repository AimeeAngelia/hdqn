#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
DEPLOY_DIR="$ROOT/deploy"

if [ ! -f "$DEPLOY_DIR/.env" ]; then
  cp "$DEPLOY_DIR/.env.example" "$DEPLOY_DIR/.env"
  RAND_SECRET="$(openssl rand -base64 32 | tr -d '\n')"
  sed -i "s|replace-with-random-secret-key|$RAND_SECRET|g" "$DEPLOY_DIR/.env"
  echo "已生成 $DEPLOY_DIR/.env，请先检查并修改数据库与初始管理员密码后再重新运行本脚本！"
  exit 1
fi

cd "$DEPLOY_DIR"
docker compose --env-file .env up -d --build
docker compose --env-file .env ps

echo "==> 等待后端健康检查就绪..."
for i in $(seq 1 30); do
  if curl -fsS http://127.0.0.1/api/v1/health | grep -q '"UP"'; then
    echo "✅ HDQN 综合管理平台部署成功！"
    echo "   门户首页：http://<服务器IP>/"
    echo "   工作平台：http://<服务器IP>/app/"
    exit 0
  fi
  sleep 2
done

echo "❌ 等待健康检查超时，请执行：docker compose logs backend"
exit 1
