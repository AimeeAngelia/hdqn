#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
#  HDQN 综合管理平台 · 统一安装向导（仿 3x-ui 交互体验）
#  支持：
#    1) 在线安装：bash <(curl -fsSL https://gitee.com/yhaijr/hdqn/raw/main/install.sh)
#    2) 离线安装：解压离线安装包后执行 bash install.sh（自动识别 offline-manifest.json）
#    3) 两种运行方式：Docker Compose / systemd 裸机单 JAR
#    4) 安装时仅配置必要参数（端口、监听地址、数据库模式、JVM 内存）
#       管理员账号密码、站点名称、默认外观等全部在首次打开网页时设置！
# ==============================================================================

REPO_URL="${HDQN_REPO_URL:-https://gitee.com/yhaijr/hdqn.git}"
REPO_BRANCH="${HDQN_REPO_BRANCH:-main}"
INSTALL_DIR="${HDQN_INSTALL_DIR:-/opt/hdqn}"
CLI_BIN="/usr/local/bin/hdqn"

GREEN='\033[0;32m'
BLUE='\033[0;34m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
BOLD='\033[1m'
NC='\033[0m'

info()  { echo -e "${BLUE}[INFO]${NC} $*"; }
ok()    { echo -e "${GREEN}[OK]${NC} $*"; }
warn()  { echo -e "${YELLOW}[WARN]${NC} $*"; }
err()   { echo -e "${RED}[ERROR]${NC} $*" >&2; }

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]:-$0}")" 2>/dev/null && pwd || echo "")"
OFFLINE_BUNDLE=false
if [ -n "$SCRIPT_DIR" ] && [ -f "$SCRIPT_DIR/offline-manifest.json" ] && [ -f "$SCRIPT_DIR/hdqn-platform.jar" ]; then
  OFFLINE_BUNDLE=true
fi

SUDO=""
if [ "$(id -u)" -ne 0 ]; then
  if command -v sudo >/dev/null 2>&1; then
    SUDO="sudo"
  else
    err "请使用 root 用户或安装 sudo 后运行本安装脚本"
    exit 1
  fi
fi

rand_secret() {
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -base64 32 | tr -d '\n/+=' | cut -c1-32
  else
    head -c 32 /dev/urandom | base64 | tr -d '\n/+=' | cut -c1-32
  fi
}

detect_mem_tier() {
  local mem_mb=4096
  if [ -r /proc/meminfo ]; then
    local kb
    kb="$(awk '/MemTotal/ {print $2}' /proc/meminfo || true)"
    [ -n "$kb" ] && mem_mb=$((kb / 1024))
  fi
  if [ "$mem_mb" -lt 3000 ]; then
    echo "1"
  elif [ "$mem_mb" -lt 6500 ]; then
    echo "2"
  else
    echo "3"
  fi
}

port_in_use() {
  local p="$1"
  if command -v ss >/dev/null 2>&1; then
    ss -tlnH "sport = :$p" 2>/dev/null | grep -q .
  elif command -v netstat >/dev/null 2>&1; then
    netstat -tln 2>/dev/null | awk '{print $4}' | grep -qE "[:.]$p$"
  else
    return 1
  fi
}

detect_ip() {
  local ip
  ip="$(curl -fsS --max-time 3 https://api.ipify.org 2>/dev/null || true)"
  if [ -z "$ip" ]; then
    ip="$(hostname -I 2>/dev/null | awk '{print $1}' || true)"
  fi
  echo "${ip:-127.0.0.1}"
}

ensure_docker() {
  if ! command -v docker >/dev/null 2>&1; then
    if [ "$OFFLINE_BUNDLE" = true ]; then
      err "离线环境未检测到 Docker，请先安装 Docker 或改用 systemd 模式安装"
      exit 1
    fi
    info "正在自动安装 Docker..."
    curl -fsSL https://get.docker.com | $SUDO sh
    $SUDO systemctl enable --now docker
  fi
  if ! $SUDO docker compose version >/dev/null 2>&1; then
    err "未检测到 docker compose 插件（v2），请升级 Docker 或安装 docker-compose-plugin"
    exit 1
  fi
  if [ "$OFFLINE_BUNDLE" = true ] && [ -d "$SCRIPT_DIR/images" ]; then
    info "正在导入离线 Docker 镜像..."
    for tarfile in "$SCRIPT_DIR/images"/*.tar "$SCRIPT_DIR/images"/*.tar.gz; do
      [ -f "$tarfile" ] || continue
      info "加载镜像：$(basename "$tarfile")"
      $SUDO docker load -i "$tarfile"
    done
  fi
}

ensure_java17() {
  if command -v java >/dev/null 2>&1; then
    local ver
    ver="$(java -version 2>&1 | head -n1)"
    if echo "$ver" | grep -qE '"(17|21|25)\.'; then
      ok "已检测到 Java 运行时：$ver"
      return 0
    fi
  fi
  if [ "$OFFLINE_BUNDLE" = true ]; then
    err "未检测到 Java 17+，离线安装 systemd 模式请先安装 openjdk-17-jre-headless"
    exit 1
  fi
  info "正在安装 OpenJDK 17..."
  $SUDO apt-get update -y
  $SUDO apt-get install -y openjdk-17-jre-headless curl tar
}

prepare_files() {
  $SUDO mkdir -p "$INSTALL_DIR"
  if [ "$OFFLINE_BUNDLE" = true ]; then
    info "检测到离线安装包，正在同步到 $INSTALL_DIR ..."
    if [ "$SCRIPT_DIR" != "$INSTALL_DIR" ]; then
      $SUDO cp -r "$SCRIPT_DIR"/* "$INSTALL_DIR"/
    fi
  else
    info "正在从 Gitee 拉取最新版源码 ($REPO_BRANCH) ..."
    $SUDO apt-get update -y >/dev/null 2>&1 || true
    command -v git >/dev/null 2>&1 || $SUDO apt-get install -y git curl tar ca-certificates
    if [ -d "$INSTALL_DIR/.git" ]; then
      $SUDO chown -R "$(id -u):$(id -g)" "$INSTALL_DIR" 2>/dev/null || true
      git -C "$INSTALL_DIR" fetch --depth 1 origin "$REPO_BRANCH"
      git -C "$INSTALL_DIR" reset --hard "origin/$REPO_BRANCH"
    else
      local tmpdir
      tmpdir="$(mktemp -d)"
      git clone --depth 1 --branch "$REPO_BRANCH" "$REPO_URL" "$tmpdir/hdqn"
      if [ -f "$INSTALL_DIR/deploy/.env" ]; then
        cp "$INSTALL_DIR/deploy/.env" "$tmpdir/env.bak"
      fi
      $SUDO cp -a "$tmpdir/hdqn/." "$INSTALL_DIR/"
      if [ -f "$tmpdir/env.bak" ]; then
        $SUDO mv "$tmpdir/env.bak" "$INSTALL_DIR/deploy/.env"
      fi
      rm -rf "$tmpdir"
    fi
  fi

  $SUDO sed -i 's/\r$//' "$INSTALL_DIR/install.sh" "$INSTALL_DIR/backend/mvnw" "$INSTALL_DIR/tools"/*.sh "$INSTALL_DIR/deploy/scripts"/*.sh 2>/dev/null || true
  $SUDO chmod +x "$INSTALL_DIR/install.sh" "$INSTALL_DIR/backend/mvnw" "$INSTALL_DIR/tools"/*.sh "$INSTALL_DIR/deploy/scripts"/*.sh 2>/dev/null || true
  $SUDO ln -sf "$INSTALL_DIR/deploy/scripts/hdqn-cli.sh" "$CLI_BIN"
  $SUDO chmod +x "$CLI_BIN"
  ok "已安装便利管理命令：hdqn（随时在终端输入 hdqn 打开管理菜单）"
}

echo ""
echo -e "${BOLD}${BLUE}================================================================${NC}"
if [ "$OFFLINE_BUNDLE" = true ]; then
  echo -e "${BOLD}   HDQN 综合管理平台 · 离线完整版安装向导（仿 3x-ui）${NC}"
else
  echo -e "${BOLD}   HDQN 综合管理平台 · 在线一键安装向导（仿 3x-ui）${NC}"
fi
echo -e "   安装后打开浏览器即可在网页端完成管理员账号、外观与模块设置"
echo -e "${BOLD}${BLUE}================================================================${NC}"
echo ""

echo "【1/5】选择安装与运行方式"
echo "  1) Docker Compose（推荐：环境隔离、内置可选 MySQL 8、升级回滚最省心）"
echo "  2) systemd 裸机服务（轻量：直接运行单 JAR，内存占用更低）"
read -r -p "  请选择 [1/2，默认 1]: " MODE_CHOICE
if [ "${MODE_CHOICE:-1}" = "2" ]; then
  INSTALL_MODE="systemd"
else
  INSTALL_MODE="docker"
fi
echo ""

echo "【2/5】Web 访问端口"
while true; do
  read -r -p "  请输入监听端口 [默认 80（systemd 建议 8080）]: " INPUT_PORT
  if [ -z "$INPUT_PORT" ]; then
    HTTP_PORT=$([ "$INSTALL_MODE" = "systemd" ] && echo "8080" || echo "80")
  else
    HTTP_PORT="$INPUT_PORT"
  fi
  if ! [[ "$HTTP_PORT" =~ ^[0-9]+$ ]] || [ "$HTTP_PORT" -lt 1 ] || [ "$HTTP_PORT" -gt 65535 ]; then
    warn "端口号无效：$HTTP_PORT"
    continue
  fi
  if port_in_use "$HTTP_PORT"; then
    warn "检测到端口 $HTTP_PORT 已被占用，建议更换端口（如 8080 / 18080）"
    read -r -p "  仍要使用 $HTTP_PORT 吗？[y/N]: " FORCE_PORT
    [[ "${FORCE_PORT:-N}" =~ ^[Yy]$ ]] && break
  else
    break
  fi
done
echo ""

echo "【3/5】监听地址"
echo "  1) 0.0.0.0   （默认，允许公网/局域网直接通过 IP:端口 访问）"
echo "  2) 127.0.0.1 （仅本机监听，适合配合宝塔/Nginx 反向代理与 HTTPS）"
read -r -p "  请选择 [1/2，默认 1]: " BIND_CHOICE
HTTP_BIND=$([ "${BIND_CHOICE:-1}" = "2" ] && echo "127.0.0.1" || echo "0.0.0.0")
echo ""

echo "【4/5】数据库模式"
if [ "$INSTALL_MODE" = "docker" ]; then
  echo "  1) 自动内置 MySQL 8 容器（推荐，零配置开箱即用）"
  echo "  2) 连接外部已有 MySQL 8 数据库"
  read -r -p "  请选择 [1/2，默认 1]: " DB_CHOICE
  DB_MODE=$([ "${DB_CHOICE:-1}" = "2" ] && echo "external" || echo "bundled")
else
  warn "systemd 裸机模式需连接已有的 MySQL 8 数据库（稍后也可在网页后台随时切换）"
  DB_MODE="external"
fi

if [ "$DB_MODE" = "external" ]; then
  read -r -p "  MySQL 主机地址 [默认 127.0.0.1]: " DB_HOST
  DB_HOST="${DB_HOST:-127.0.0.1}"
  read -r -p "  MySQL 端口 [默认 3306]: " DB_PORT
  DB_PORT="${DB_PORT:-3306}"
  read -r -p "  数据库名 [默认 hdqn]: " DB_NAME
  DB_NAME="${DB_NAME:-hdqn}"
  read -r -p "  数据库用户名 [默认 hdqn]: " DB_USER
  DB_USER="${DB_USER:-hdqn}"
  read -r -s -p "  数据库密码: " DB_PASSWORD
  echo ""
  read -r -p "  启用 SSL? [y/N]: " SSL_CHOICE
  DB_USE_SSL=$([[ "${SSL_CHOICE:-N}" =~ ^[Yy]$ ]] && echo "true" || echo "false")
  MYSQL_ROOT_PASSWORD="$(rand_secret)"
else
  DB_HOST="mysql"
  DB_PORT="3306"
  DB_NAME="hdqn"
  DB_USER="hdqn"
  DB_PASSWORD="$(rand_secret)"
  MYSQL_ROOT_PASSWORD="$(rand_secret)"
  DB_USE_SSL="false"
fi
echo ""

REC_TIER="$(detect_mem_tier)"
echo "【5/5】JVM 内存档位（已按本机内存推荐档位 ${REC_TIER}）"
echo "  1) 轻量档：2GB 主机（-Xms192m -Xmx384m -XX:+UseG1GC）"
echo "  2) 标准档：4GB 主机（-Xms256m -Xmx512m -XX:+UseG1GC）"
echo "  3) 充裕档：8GB+ 主机（-Xms512m -Xmx1024m -XX:+UseG1GC）"
read -r -p "  请选择 [1/2/3，默认 ${REC_TIER}]: " TIER_CHOICE
case "${TIER_CHOICE:-$REC_TIER}" in
  1) JAVA_OPTS="-Xms192m -Xmx384m -XX:+UseG1GC" ;;
  3) JAVA_OPTS="-Xms512m -Xmx1024m -XX:+UseG1GC" ;;
  *) JAVA_OPTS="-Xms256m -Xmx512m -XX:+UseG1GC" ;;
esac
APP_SECRET="$(rand_secret)"
APP_PASSWORD="unused-use-web-setup-$(rand_secret | cut -c1-8)"
echo ""

prepare_files

# 保存安装元信息供 hdqn CLI 读取
$SUDO tee "$INSTALL_DIR/deploy/install.conf" >/dev/null <<EOF
INSTALL_MODE=${INSTALL_MODE}
DB_MODE=${DB_MODE}
OFFLINE_BUNDLE=${OFFLINE_BUNDLE}
INSTALL_DIR=${INSTALL_DIR}
REPO_URL=${REPO_URL}
REPO_BRANCH=${REPO_BRANCH}
HTTP_BIND=${HTTP_BIND}
HTTP_PORT=${HTTP_PORT}
EOF
$SUDO chmod 600 "$INSTALL_DIR/deploy/install.conf"

if [ "$INSTALL_MODE" = "docker" ]; then
  ensure_docker
  ENV_FILE="$INSTALL_DIR/deploy/.env"
  $SUDO tee "$ENV_FILE" >/dev/null <<EOF
HTTP_BIND=${HTTP_BIND}
HTTP_PORT=${HTTP_PORT}
APP_TZ=Asia/Shanghai

DB_HOST=${DB_HOST}
DB_PORT=${DB_PORT}
DB_NAME=${DB_NAME}
DB_USER=${DB_USER}
DB_PASSWORD=${DB_PASSWORD}
DB_USE_SSL=${DB_USE_SSL}
MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PASSWORD}

APP_PASSWORD=${APP_PASSWORD}
APP_SECRET=${APP_SECRET}
APP_COOKIE_SECURE=auto
APP_SEED_DICTS=true
APP_AUTO_CREATE_ADMIN=false

JAVA_OPTS="${JAVA_OPTS}"
EOF
  $SUDO chmod 600 "$ENV_FILE"

  COMPOSE_ARGS=(-f "$INSTALL_DIR/deploy/docker-compose.yml")
  if [ "$OFFLINE_BUNDLE" = true ]; then
    COMPOSE_ARGS=(-f "$INSTALL_DIR/deploy/docker-compose.offline.yml")
  fi
  if [ "$DB_MODE" = "external" ]; then
    COMPOSE_ARGS+=(-f "$INSTALL_DIR/deploy/docker-compose.external-db.yml")
  fi

  cd "$INSTALL_DIR/deploy"
  if [ "$OFFLINE_BUNDLE" = true ]; then
    $SUDO docker compose --env-file "$ENV_FILE" "${COMPOSE_ARGS[@]}" up -d
  else
    $SUDO docker compose --env-file "$ENV_FILE" "${COMPOSE_ARGS[@]}" up -d --build
  fi
else
  ensure_java17
  if ! id hdqn >/dev/null 2>&1; then
    $SUDO useradd --system --home "$INSTALL_DIR" --shell /usr/sbin/nologin hdqn
  fi
  $SUDO mkdir -p "$INSTALL_DIR/data/backups" "$INSTALL_DIR/uploads" "$INSTALL_DIR/logs"

  if [ "$OFFLINE_BUNDLE" = false ]; then
    if [ ! -f "$INSTALL_DIR/hdqn-platform.jar" ]; then
      info "正在本地编译前端与后端单 JAR..."
      if ! command -v node >/dev/null 2>&1; then
        err "在线 systemd 模式编译需要 Node.js 20+ 与 JDK 17（推荐使用 Docker 模式或离线完整版安装包）"
        exit 1
      fi
      (cd "$INSTALL_DIR" && bash tools/build-all.sh)
      $SUDO cp "$INSTALL_DIR/backend/target/hdqn-platform.jar" "$INSTALL_DIR/hdqn-platform.jar"
    fi
  fi

  SYS_ENV="$INSTALL_DIR/hdqn-platform.env"
  $SUDO tee "$SYS_ENV" >/dev/null <<EOF
PORT=${HTTP_PORT}
HOST=${HTTP_BIND}
APP_TZ=Asia/Shanghai

DB_HOST=${DB_HOST}
DB_PORT=${DB_PORT}
DB_NAME=${DB_NAME}
DB_USER=${DB_USER}
DB_PASSWORD=${DB_PASSWORD}
DB_USE_SSL=${DB_USE_SSL}

APP_SECRET=${APP_SECRET}
APP_COOKIE_SECURE=auto
APP_SEED_DICTS=true
APP_AUTO_CREATE_ADMIN=false
APP_DATA_DIR=${INSTALL_DIR}/data
UPLOAD_DIR=${INSTALL_DIR}/uploads

JAVA_OPTS="${JAVA_OPTS}"
EOF
  $SUDO chmod 600 "$SYS_ENV"
  $SUDO chown -R hdqn:hdqn "$INSTALL_DIR/data" "$INSTALL_DIR/uploads" "$INSTALL_DIR/logs" "$SYS_ENV"
  $SUDO cp "$INSTALL_DIR/deploy/systemd/hdqn-platform.service" /etc/systemd/system/hdqn-platform.service
  $SUDO systemctl daemon-reload
  $SUDO systemctl enable --now hdqn-platform.service
fi

CHECK_HOST=$([ "$HTTP_BIND" = "0.0.0.0" ] && echo "127.0.0.1" || echo "$HTTP_BIND")
info "正在等待平台健康检查就绪..."
READY=false
for _ in $(seq 1 50); do
  if curl -fsS "http://${CHECK_HOST}:${HTTP_PORT}/api/v1/health" 2>/dev/null | grep -q '"UP"'; then
    READY=true
    break
  fi
  sleep 2
done

PUBLIC_IP="$(detect_ip)"
echo ""
echo -e "${GREEN}${BOLD}================================================================${NC}"
if [ "$READY" = true ]; then
  echo -e "${GREEN}${BOLD}  ✅ HDQN 综合管理平台安装成功！${NC}"
else
  echo -e "${YELLOW}${BOLD}  ⚠️ 服务已启动，健康检查仍在初始化（可稍后运行 hdqn logs 查看）${NC}"
fi
echo ""
echo -e "  ${BOLD}公开门户首页${NC}：http://${PUBLIC_IP}:${HTTP_PORT}/"
echo -e "  ${BOLD}首次初始化向导${NC}：http://${PUBLIC_IP}:${HTTP_PORT}/app/"
echo -e "  （首次打开 /app/ 将自动进入网页初始化向导，设置管理员账号、站点名称与外观）"
echo ""
echo -e "  ${BOLD}便利管理命令${NC}：在终端输入 ${GREEN}hdqn${NC} 打开仿 3x-ui 交互管理菜单"
echo -e "  常用子命令：hdqn status | hdqn restart | hdqn update | hdqn backup | hdqn migrate-db | hdqn migrate-server"
echo -e "${GREEN}${BOLD}================================================================${NC}"
