#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
DEPLOY_DIR="$ROOT/deploy"
ENV_FILE="$DEPLOY_DIR/.env"
NON_INTERACTIVE=false

for arg in "$@"; do
  case "$arg" in
    --non-interactive|-y)
      NON_INTERACTIVE=true
      ;;
  esac
done

rand_secret() {
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -base64 32 | tr -d '\n/+=' | cut -c1-32
  else
    head -c 32 /dev/urandom | base64 | tr -d '\n/+=' | cut -c1-32
  fi
}

rand_pass() {
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -base64 24 | tr -d '\n/+=' | cut -c1-16
  else
    head -c 24 /dev/urandom | base64 | tr -d '\n/+=' | cut -c1-16
  fi
}

detect_java_opts() {
  local mem_mb=4096
  if [ -r /proc/meminfo ]; then
    local kb
    kb="$(awk '/MemTotal/ {print $2}' /proc/meminfo || true)"
    if [ -n "$kb" ]; then
      mem_mb=$((kb / 1024))
    fi
  fi
  if [ "$mem_mb" -lt 3000 ]; then
    echo "1"
  elif [ "$mem_mb" -lt 6500 ]; then
    echo "2"
  else
    echo "3"
  fi
}

GENERATED_ADMIN_PASS=""
RUN_WIZARD=true

if [ -f "$ENV_FILE" ]; then
  if [ "$NON_INTERACTIVE" = true ]; then
    RUN_WIZARD=false
  else
    echo "检测到已有配置文件：$ENV_FILE"
    echo "  1) 直接沿用现有配置重新构建并部署（默认，直接回车）"
    echo "  2) 重新运行交互式配置向导（将覆盖 .env）"
    read -r -p "请选择 [1/2]: " CHOICE
    if [ "${CHOICE:-1}" != "2" ]; then
      RUN_WIZARD=false
    fi
  fi
fi

if [ "$RUN_WIZARD" = true ]; then
  if [ "$NON_INTERACTIVE" = true ]; then
    HTTP_BIND="${HTTP_BIND:-0.0.0.0}"
    HTTP_PORT="${HTTP_PORT:-80}"
    APP_PASSWORD="${APP_PASSWORD:-$(rand_pass)}"
    GENERATED_ADMIN_PASS="$APP_PASSWORD"
    APP_COOKIE_SECURE="${APP_COOKIE_SECURE:-auto}"
    JAVA_OPTS="${JAVA_OPTS:--Xms256m -Xmx512m -XX:+UseG1GC}"
    DB_PASSWORD="${DB_PASSWORD:-$(rand_secret)}"
    MYSQL_ROOT_PASSWORD="${MYSQL_ROOT_PASSWORD:-$(rand_secret)}"
    APP_SECRET="${APP_SECRET:-$(rand_secret)}"
  else
    echo ""
    echo "============================================================"
    echo "  HDQN 综合管理平台 · 交互式极简部署向导（Ubuntu 22.04）"
    echo "  内部数据库密码与签名密钥将自动强随机生成，仅需确认 4 项"
    echo "============================================================"
    echo ""

    echo "【1/4】Web 访问端口 (HTTP_PORT)"
    echo "  说明：浏览器访问平台的端口。80 端口空闲直接回车；如已被其他站点/宝塔/Nginx 占用，可填 8080 或 18080。"
    read -r -p "  请输入端口 [默认 80]: " INPUT_PORT
    HTTP_BIND="${HTTP_BIND:-0.0.0.0}"
    HTTP_PORT="${INPUT_PORT:-80}"
    if ! [[ "$HTTP_PORT" =~ ^[0-9]+$ ]] || [ "$HTTP_PORT" -lt 1 ] || [ "$HTTP_PORT" -gt 65535 ]; then
      echo "❌ 端口号无效：$HTTP_PORT"
      exit 1
    fi
    echo ""

    echo "【2/4】总系统管理员 admin 初始口令 (APP_PASSWORD)"
    echo "  说明：仅首次空库启动时生效，用于登录平台总控台并分配各子系统管理员/成员。直接回车将自动生成 16 位强随机口令。"
    while true; do
      read -r -s -p "  请输入初始口令（至少 8 位，或直接回车自动生成）: " INPUT_PASS
      echo ""
      if [ -z "$INPUT_PASS" ]; then
        APP_PASSWORD="$(rand_pass)"
        GENERATED_ADMIN_PASS="$APP_PASSWORD"
        echo "  ✅ 已自动生成强随机初始口令（部署完成后将仅显示一次）"
        break
      elif [ "${#INPUT_PASS}" -ge 8 ]; then
        APP_PASSWORD="$INPUT_PASS"
        break
      else
        echo "  ⚠️ 口令至少 8 位，请重新输入（或直接回车自动生成）"
      fi
    done
    echo ""

    echo "【3/4】HTTPS 安全 Cookie 策略 (APP_COOKIE_SECURE)"
    echo "  说明："
    echo "    1) auto   （推荐）自动识别：直接用 HTTP IP 可正常登录，套上 HTTPS 域名/反代后自动启用 Secure"
    echo "    2) always 强制仅允许 HTTPS 登录（仅在已配置好 SSL 证书时选择）"
    echo "    3) never  纯内网 HTTP 环境，永不启用 Secure"
    read -r -p "  请选择 [1/2/3，默认 1]: " INPUT_COOKIE
    case "${INPUT_COOKIE:-1}" in
      2|always) APP_COOKIE_SECURE="always" ;;
      3|never)  APP_COOKIE_SECURE="never" ;;
      *)        APP_COOKIE_SECURE="auto" ;;
    esac
    echo ""

    REC_TIER="$(detect_java_opts)"
    echo "【4/4】后端 JVM 内存档位 (JAVA_OPTS)"
    echo "  说明：限制 Java 进程最大堆内存，防止小内存云服务器被 OOM 强杀（已根据本机物理内存自动推荐档位 ${REC_TIER}）。"
    echo "    1) 轻量档：2GB 内存主机（-Xms192m -Xmx384m -XX:+UseG1GC）"
    echo "    2) 标准档：4GB 内存主机（-Xms256m -Xmx512m -XX:+UseG1GC）"
    echo "    3) 充裕档：8GB+ 内存主机（-Xms512m -Xmx1024m -XX:+UseG1GC）"
    read -r -p "  请选择 [1/2/3，默认 ${REC_TIER}]: " INPUT_TIER
    case "${INPUT_TIER:-$REC_TIER}" in
      1) JAVA_OPTS="-Xms192m -Xmx384m -XX:+UseG1GC" ;;
      3) JAVA_OPTS="-Xms512m -Xmx1024m -XX:+UseG1GC" ;;
      *) JAVA_OPTS="-Xms256m -Xmx512m -XX:+UseG1GC" ;;
    esac
    echo ""

    DB_PASSWORD="$(rand_secret)"
    MYSQL_ROOT_PASSWORD="$(rand_secret)"
    APP_SECRET="$(rand_secret)"
  fi

  cat > "$ENV_FILE" <<EOF
# 由 deploy/scripts/deploy-ubuntu.sh 自动生成（内网密钥请勿提交到 Git）
HTTP_BIND=${HTTP_BIND:-0.0.0.0}
HTTP_PORT=${HTTP_PORT}
APP_TZ=Asia/Shanghai

# MySQL 8（仅 Docker 内网通信，不暴露宿主机端口）
DB_NAME=hdqn
DB_USER=hdqn
DB_PASSWORD=${DB_PASSWORD}
MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PASSWORD}

# 平台总系统管理员初始口令与会话签名密钥
APP_PASSWORD=${APP_PASSWORD}
APP_SECRET=${APP_SECRET}
APP_COOKIE_SECURE=${APP_COOKIE_SECURE}
APP_SEED_DICTS=true

# JVM 堆内存
JAVA_OPTS="${JAVA_OPTS}"
EOF
  chmod 600 "$ENV_FILE"
  echo "✅ 已写入配置文件：$ENV_FILE（权限 600）"
fi

# 读取端口供健康检查与提示使用
# shellcheck disable=SC1090
source "$ENV_FILE"
CHECK_HOST="${HTTP_BIND:-127.0.0.1}"
if [ "$CHECK_HOST" = "0.0.0.0" ] || [ "$CHECK_HOST" = "::" ]; then
  CHECK_HOST="127.0.0.1"
fi
CHECK_PORT="${HTTP_PORT:-80}"

if docker info >/dev/null 2>&1; then
  DOCKER_CMD=(docker)
else
  DOCKER_CMD=(sudo docker)
fi

cd "$DEPLOY_DIR"
"${DOCKER_CMD[@]}" compose --env-file "$ENV_FILE" up -d --build
"${DOCKER_CMD[@]}" compose --env-file "$ENV_FILE" ps

echo "==> 等待后端健康检查就绪..."
for _ in $(seq 1 45); do
  if curl -fsS "http://${CHECK_HOST}:${CHECK_PORT}/api/v1/health" | grep -q '"UP"'; then
    echo ""
    echo "============================================================"
    echo "  ✅ HDQN 综合管理平台部署成功！"
    echo "  公开门户首页：http://<服务器IP>:${CHECK_PORT}/"
    echo "  统一工作平台：http://<服务器IP>:${CHECK_PORT}/app/"
    echo "  总管理员账号：admin"
    if [ -n "$GENERATED_ADMIN_PASS" ]; then
      echo "  自动生成初始口令：${GENERATED_ADMIN_PASS}"
      echo "  ⚠️ 请立即记录并登录平台修改口令！"
    else
      echo "  初始口令：你刚刚填写或原有 .env 中的 APP_PASSWORD（仅首次空库有效）"
    fi
    echo "  冒烟验收：bash deploy/scripts/api-smoke.sh http://${CHECK_HOST}:${CHECK_PORT} admin '<口令>'"
    echo "============================================================"
    exit 0
  fi
  sleep 2
done

echo "❌ 等待健康检查超时，请执行：${DOCKER_CMD[*]} compose --env-file $ENV_FILE logs backend"
exit 1
