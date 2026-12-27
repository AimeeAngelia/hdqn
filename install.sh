#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
#  HDQN 综合管理平台 · 交互式安装向导
#  支持：
#    1) 在线安装：bash <(curl -fsSL https://gh-proxy.com/https://github.com/AimeeAngelia/hdqn/releases/latest/download/hdqn-online-install.sh)
#       （默认拉取 GitHub Release 预构建包并自动回退国内加速镜像；安装 Docker 使用阿里云镜像源）
#    2) 离线安装：解压离线完整包后执行 bash install.sh
#       （自动探测 offline-manifest.json、内置 JRE 17、离线 Docker .deb 与容器镜像）
#    3) 自动创建专用系统用户（默认 hdqn），隔离运行与数据目录权限
#    4) 数据库支持：SQLite（零依赖单文件库）/ 内置 MySQL 8 容器 / 外部已有 MySQL 8
#    5) 管理员账号密码、站点名称与默认外观全部在首次打开网页 /app/ 时设置
# ==============================================================================

REPO_URL="${HDQN_REPO_URL:-https://github.com/AimeeAngelia/hdqn.git}"
REPO_BRANCH="${HDQN_REPO_BRANCH:-main}"
GITHUB_REPO="${HDQN_GITHUB_REPO:-AimeeAngelia/hdqn}"
RELEASE_VERSION="${HDQN_RELEASE_VERSION:-latest}"
RELEASE_TARBALL="${HDQN_RELEASE_TARBALL:-}"
INSTALL_DIR="${HDQN_INSTALL_DIR:-/opt/hdqn}"
CLI_BIN="/usr/local/bin/hdqn"

GREEN='\033[0;32m'
CYAN='\033[0;36m'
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
HAS_BUNDLED_JRE=false
HAS_BUNDLED_DOCKER_DEBS=false
HAS_BUNDLED_IMAGES=false

if [ -n "$SCRIPT_DIR" ] && [ -f "$SCRIPT_DIR/offline-manifest.json" ] && [ -f "$SCRIPT_DIR/hdqn-platform.jar" ]; then
  OFFLINE_BUNDLE=true
  [ -x "$SCRIPT_DIR/runtime/jre17/bin/java" ] && HAS_BUNDLED_JRE=true
  ls "$SCRIPT_DIR/debs/docker"/*.deb >/dev/null 2>&1 && HAS_BUNDLED_DOCKER_DEBS=true
  ls "$SCRIPT_DIR/images"/*.tar "$SCRIPT_DIR/images"/*.tar.gz >/dev/null 2>&1 && HAS_BUNDLED_IMAGES=true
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

# 探测基础环境
HAS_DOCKER=false
HAS_COMPOSE=false
HAS_JAVA17=false
JAVA_BIN="java"
HAS_MYSQL_CLIENT=false
HAS_MYSQL_SERVER=false
HAS_NODE=false

command -v docker >/dev/null 2>&1 && HAS_DOCKER=true
if [ "$HAS_DOCKER" = true ] && $SUDO docker compose version >/dev/null 2>&1; then
  HAS_COMPOSE=true
fi
if command -v java >/dev/null 2>&1; then
  JAVA_VER="$(java -version 2>&1 | head -n1 || true)"
  if echo "$JAVA_VER" | grep -qE '"(17|21|22|23|24|25)\.'; then
    HAS_JAVA17=true
    JAVA_BIN="$(command -v java)"
  fi
fi
command -v mysql >/dev/null 2>&1 && HAS_MYSQL_CLIENT=true
(systemctl is-active --quiet mysql 2>/dev/null || systemctl is-active --quiet mariadb 2>/dev/null) && HAS_MYSQL_SERVER=true
command -v node >/dev/null 2>&1 && HAS_NODE=true

DOCKER_READY_TAG=""
if [ "$HAS_DOCKER" = true ] && [ "$HAS_COMPOSE" = true ]; then
  DOCKER_READY_TAG="${GREEN}[已就绪]${NC}"
elif [ "$OFFLINE_BUNDLE" = true ] && [ "$HAS_BUNDLED_DOCKER_DEBS" = true ] && [ "$HAS_BUNDLED_IMAGES" = true ]; then
  DOCKER_READY_TAG="${CYAN}[离线内置 .deb + 镜像]${NC}"
elif [ "$OFFLINE_BUNDLE" = false ]; then
  DOCKER_READY_TAG="${YELLOW}[在线自动安装（阿里云镜像）]${NC}"
else
  DOCKER_READY_TAG="${RED}[缺少 Docker 环境]${NC}"
fi

SYSTEMD_READY_TAG=""
if [ "$HAS_JAVA17" = true ]; then
  SYSTEMD_READY_TAG="${GREEN}[已就绪 · 系统 Java]${NC}"
elif [ "$HAS_BUNDLED_JRE" = true ]; then
  SYSTEMD_READY_TAG="${CYAN}[离线内置便携 JRE 17]${NC}"
elif [ "$OFFLINE_BUNDLE" = false ]; then
  SYSTEMD_READY_TAG="${YELLOW}[在线自动安装 OpenJDK 17]${NC}"
else
  SYSTEMD_READY_TAG="${RED}[缺少 Java 17+]${NC}"
fi

rand_secret() {
  if command -v openssl >/dev/null 2>&1; then
    openssl rand -base64 32 | tr -d '\n/+=' | cut -c1-32
  else
    head -c 32 /dev/urandom | base64 | tr -d '\n/+=' | cut -c1-32
  fi
}

detect_mem_mb() {
  local mem_mb=4096
  if [ -r /proc/meminfo ]; then
    local kb
    kb="$(awk '/MemTotal/ {print $2}' /proc/meminfo || true)"
    [ -n "$kb" ] && mem_mb=$((kb / 1024))
  fi
  echo "$mem_mb"
}

detect_mem_tier() {
  local mem_mb
  mem_mb="$(detect_mem_mb)"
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

ensure_service_user() {
  local user="$1"
  local mode="$2"
  local shell_path="/usr/sbin/nologin"
  if [ "$mode" = "docker" ]; then
    shell_path="/usr/sbin/nologin"
  fi
  if ! getent group "$user" >/dev/null 2>&1; then
    $SUDO groupadd --system "$user"
    ok "已创建专用系统用户组：$user"
  fi
  if ! id "$user" >/dev/null 2>&1; then
    $SUDO useradd --system --gid "$user" --home-dir "$INSTALL_DIR" --create-home --shell "$shell_path" "$user"
    ok "已创建专用系统用户：$user（home: $INSTALL_DIR）"
  else
    ok "专用系统用户已存在：$user"
  fi
  if [ "$mode" = "docker" ] && getent group docker >/dev/null 2>&1; then
    $SUDO usermod -aG docker "$user" 2>/dev/null || true
  fi
}

ensure_docker() {
  if [ "$HAS_DOCKER" = false ]; then
    if [ "$OFFLINE_BUNDLE" = true ] && [ "$HAS_BUNDLED_DOCKER_DEBS" = true ]; then
      info "正在从离线包安装 Docker (.deb)..."
      $SUDO dpkg -i "$SCRIPT_DIR/debs/docker"/*.deb || $SUDO apt-get -o Dpkg::Options::="--force-confdef" install -f -y
      $SUDO systemctl enable --now docker
      HAS_DOCKER=true
      HAS_COMPOSE=true
    elif [ "$OFFLINE_BUNDLE" = false ]; then
      info "正在自动安装 Docker（优先使用阿里云国内镜像）..."
      if ! curl -fsSL https://get.docker.com | $SUDO sh -s -- --mirror Aliyun; then
        warn "阿里云镜像安装失败，切换官方源重试..."
        curl -fsSL https://get.docker.com | $SUDO sh
      fi
      $SUDO systemctl enable --now docker
      HAS_DOCKER=true
      $SUDO docker compose version >/dev/null 2>&1 && HAS_COMPOSE=true
    else
      err "离线环境缺少 Docker，且当前离线包未附带 debs/docker/*.deb"
      exit 1
    fi
  fi
  if ! $SUDO docker compose version >/dev/null 2>&1; then
    err "未检测到 docker compose 插件（v2），请升级 Docker 或改用 systemd 模式"
    exit 1
  fi
  if [ "$OFFLINE_BUNDLE" = true ] && [ "$HAS_BUNDLED_IMAGES" = true ]; then
    info "正在导入离线 Docker 容器镜像..."
    for tarfile in "$SCRIPT_DIR/images"/*.tar "$SCRIPT_DIR/images"/*.tar.gz; do
      [ -f "$tarfile" ] || continue
      info "加载镜像：$(basename "$tarfile")"
      $SUDO docker load -i "$tarfile"
    done
  fi
}

ensure_java17() {
  if [ "$HAS_JAVA17" = true ]; then
    ok "使用系统 Java 运行时：$JAVA_BIN"
    return 0
  fi
  if [ -x "$INSTALL_DIR/runtime/jre17/bin/java" ]; then
    JAVA_BIN="$INSTALL_DIR/runtime/jre17/bin/java"
    ok "已启用离线内置便携 JRE 17：$JAVA_BIN"
    return 0
  fi
  if [ "$HAS_BUNDLED_JRE" = true ]; then
    $SUDO mkdir -p "$INSTALL_DIR/runtime"
    $SUDO cp -a "$SCRIPT_DIR/runtime/jre17" "$INSTALL_DIR/runtime/jre17"
    $SUDO chmod +x "$INSTALL_DIR/runtime/jre17/bin/java"
    JAVA_BIN="$INSTALL_DIR/runtime/jre17/bin/java"
    ok "已启用离线内置便携 JRE 17：$JAVA_BIN"
    return 0
  fi
  if [ "$OFFLINE_BUNDLE" = true ]; then
    err "离线环境未检测到 Java 17+，且当前离线包未包含 runtime/jre17"
    exit 1
  fi
  info "正在安装 OpenJDK 17..."
  $SUDO apt-get update -y
  $SUDO apt-get install -y openjdk-17-jre-headless curl tar
  JAVA_BIN="$(command -v java)"
}

download_with_mirrors() {
  local raw_url="$1"
  local dest="$2"
  if [[ "$raw_url" == https://github.com/* ]]; then
    for prefix in "https://gh-proxy.com/" "https://ghfast.top/" ""; do
      info "尝试下载：${prefix}${raw_url}"
      if curl -fL --connect-timeout 10 --max-time 300 "${prefix}${raw_url}" -o "$dest"; then
        return 0
      fi
      warn "该节点下载失败，尝试下一个镜像..."
    done
    return 1
  fi
  curl -fL --connect-timeout 10 --max-time 300 "$raw_url" -o "$dest"
}

prepare_files() {
  $SUDO mkdir -p "$INSTALL_DIR"
  if [ "$OFFLINE_BUNDLE" = true ]; then
    info "检测到离线完整安装包，正在同步至 $INSTALL_DIR ..."
    if [ "$SCRIPT_DIR" != "$INSTALL_DIR" ]; then
      $SUDO cp -a "$SCRIPT_DIR/." "$INSTALL_DIR/"
    fi
  elif [ -n "$RELEASE_TARBALL" ] || [ -n "$GITHUB_REPO" ]; then
    local dl_url="$RELEASE_TARBALL"
    if [ -z "$dl_url" ] && [ -n "$GITHUB_REPO" ]; then
      if [ "$RELEASE_VERSION" = "latest" ]; then
        dl_url="https://github.com/${GITHUB_REPO}/releases/latest/download/hdqn-release-linux-amd64.tar.gz"
      else
        dl_url="https://github.com/${GITHUB_REPO}/releases/download/${RELEASE_VERSION}/hdqn-release-linux-amd64.tar.gz"
      fi
    fi
    info "正在下载预构建在线发布包（免服务器编译）..."
    local tmpdir
    tmpdir="$(mktemp -d)"
    if ! download_with_mirrors "$dl_url" "$tmpdir/release.tar.gz"; then
      err "下载预构建发布包失败：$dl_url"
      rm -rf "$tmpdir"
      exit 1
    fi
    tar -xzf "$tmpdir/release.tar.gz" -C "$tmpdir"
    local src
    src="$(find "$tmpdir" -maxdepth 2 -name hdqn-platform.jar -printf '%h\n' | head -n1)"
    [ -n "$src" ] || { err "发布包内未找到 hdqn-platform.jar"; rm -rf "$tmpdir"; exit 1; }
    $SUDO cp -a "$src/." "$INSTALL_DIR/"
    rm -rf "$tmpdir"
    OFFLINE_BUNDLE=true
    [ -x "$INSTALL_DIR/runtime/jre17/bin/java" ] && HAS_BUNDLED_JRE=true
  else
    info "正在从 Git 仓库拉取最新版源码 ($REPO_BRANCH)..."
    command -v git >/dev/null 2>&1 || { $SUDO apt-get update -y && $SUDO apt-get install -y git curl tar ca-certificates; }
    if [ -d "$INSTALL_DIR/.git" ]; then
      $SUDO chown -R "$(id -u):$(id -g)" "$INSTALL_DIR" 2>/dev/null || true
      git -C "$INSTALL_DIR" fetch --depth 1 origin "$REPO_BRANCH"
      git -C "$INSTALL_DIR" reset --hard "origin/$REPO_BRANCH"
    else
      local tmpdir
      tmpdir="$(mktemp -d)"
      git clone --depth 1 --branch "$REPO_BRANCH" "$REPO_URL" "$tmpdir/hdqn"
      [ -f "$INSTALL_DIR/deploy/.env" ] && cp "$INSTALL_DIR/deploy/.env" "$tmpdir/env.bak"
      $SUDO cp -a "$tmpdir/hdqn/." "$INSTALL_DIR/"
      [ -f "$tmpdir/env.bak" ] && $SUDO mv "$tmpdir/env.bak" "$INSTALL_DIR/deploy/.env"
      rm -rf "$tmpdir"
    fi
  fi

  $SUDO sed -i 's/\r$//' "$INSTALL_DIR/install.sh" "$INSTALL_DIR/backend/mvnw" "$INSTALL_DIR/tools"/*.sh "$INSTALL_DIR/deploy/scripts"/*.sh 2>/dev/null || true
  $SUDO chmod +x "$INSTALL_DIR/install.sh" "$INSTALL_DIR/backend/mvnw" "$INSTALL_DIR/tools"/*.sh "$INSTALL_DIR/deploy/scripts"/*.sh 2>/dev/null || true
  $SUDO ln -sf "$INSTALL_DIR/deploy/scripts/hdqn-cli.sh" "$CLI_BIN"
  $SUDO chmod +x "$CLI_BIN"
  ok "已安装运维管理命令：hdqn（随时在终端输入 hdqn 打开管理菜单）"
}

MEM_MB="$(detect_mem_mb)"
echo ""
echo -e "${BOLD}${BLUE}================================================================${NC}"
if [ "$OFFLINE_BUNDLE" = true ]; then
  echo -e "${BOLD}   HDQN 综合管理平台 · 离线安装包交互式安装向导${NC}"
else
  echo -e "${BOLD}   HDQN 综合管理平台 · 在线一键交互式安装向导${NC}"
fi
echo -e "   安装后打开浏览器即可在网页端完成管理员账号、外观与模块设置"
echo -e "${BOLD}${BLUE}================================================================${NC}"
echo ""
echo -e "${BOLD}【环境预检报告】${NC}"
echo -e "  · 安装包类型：$([ "$OFFLINE_BUNDLE" = true ] && echo -e "${CYAN}离线预构建包${NC}" || echo -e "${BLUE}在线源码/发布包 (${REPO_BRANCH})${NC}")"
echo -e "  · 宿主机内存：${MEM_MB} MB"
echo -e "  · Docker / Compose：$([ "$HAS_DOCKER" = true ] && echo -e "${GREEN}已安装${NC}" || echo -e "${YELLOW}未安装${NC}") / $([ "$HAS_COMPOSE" = true ] && echo -e "${GREEN}已就绪${NC}" || echo -e "${YELLOW}未就绪${NC}")"
echo -e "  · 系统 Java 17+：$([ "$HAS_JAVA17" = true ] && echo -e "${GREEN}已安装 ($JAVA_BIN)${NC}" || echo -e "${YELLOW}未安装${NC}")"
echo -e "  · 本机 MySQL 服务：$([ "$HAS_MYSQL_SERVER" = true ] && echo -e "${GREEN}运行中${NC}" || echo -e "未运行（可选 SQLite 或 Docker 内置 MySQL）")"
if [ "$OFFLINE_BUNDLE" = true ]; then
  echo -e "  · 离线附加组件：便携 JRE17=$([ "$HAS_BUNDLED_JRE" = true ] && echo '有' || echo '无') | Docker .deb=$([ "$HAS_BUNDLED_DOCKER_DEBS" = true ] && echo '有' || echo '无') | 镜像包=$([ "$HAS_BUNDLED_IMAGES" = true ] && echo '有' || echo '无')"
fi
echo ""

# 【1/5】选择安装模式（含离线缺环境智能引导）
echo "【1/5】选择安装与运行方式"
echo -e "  1) Docker Compose（推荐：隔离部署）  ${DOCKER_READY_TAG}"
echo -e "  2) systemd 裸机单 JAR（轻量省内存）  ${SYSTEMD_READY_TAG}"
while true; do
  read -r -p "  请选择 [1/2，默认 1]: " MODE_CHOICE
  MODE_CHOICE="${MODE_CHOICE:-1}"
  if [ "$MODE_CHOICE" = "1" ]; then
    if [ "$OFFLINE_BUNDLE" = true ] && { [ "$HAS_DOCKER" = false ] || [ "$HAS_COMPOSE" = false ]; } && [ "$HAS_BUNDLED_DOCKER_DEBS" = false ]; then
      echo ""
      warn "当前离线环境未安装 Docker，且离线包未附带 Docker .deb 安装包。"
      echo "  1) 自动切换为 systemd 单 JAR 模式（推荐，配合 SQLite 零依赖启动）"
      echo "  2) 查看手动离线补齐 Docker 的方法并退出"
      echo "  3) 重新选择"
      read -r -p "  请选择 [1/2/3，默认 1]: " FB_CHOICE
      if [ "${FB_CHOICE:-1}" = "1" ]; then
        INSTALL_MODE="systemd"
        break
      elif [ "${FB_CHOICE:-1}" = "2" ]; then
        echo "  提示：请在联网构建机执行 bash tools/build-offline-bundle.sh --full-offline 重新打包，或在目标机手动安装 Docker 与 docker-compose-plugin。"
        exit 0
      else
        continue
      fi
    fi
    INSTALL_MODE="docker"
    break
  elif [ "$MODE_CHOICE" = "2" ]; then
    if [ "$OFFLINE_BUNDLE" = true ] && [ "$HAS_JAVA17" = false ] && [ "$HAS_BUNDLED_JRE" = false ]; then
      echo ""
      warn "当前离线环境未检测到 Java 17+，且离线包未附带便携 JRE 17。"
      if [ "$HAS_DOCKER" = true ] && [ "$HAS_COMPOSE" = true ]; then
        echo "  1) 自动切换为 Docker Compose 模式（当前已就绪）"
        echo "  2) 退出并先安装 openjdk-17-jre-headless"
        read -r -p "  请选择 [1/2，默认 1]: " FB2
        if [ "${FB2:-1}" = "1" ]; then
          INSTALL_MODE="docker"
          break
        fi
      fi
      echo "  提示：请在构建机执行 bash tools/build-offline-bundle.sh --with-jre（或 Windows 执行 pwsh tools/build-offline-bundle.ps1 -WithJre）打包便携 JRE 17。"
      exit 1
    fi
    INSTALL_MODE="systemd"
    break
  else
    warn "请输入 1 或 2"
  fi
done
echo ""

# 【2/5】专用运行用户
DEFAULT_USER="${HDQN_USER:-hdqn}"
echo "【2/5】创建平台专用系统用户"
echo "  说明：为提升安全性，安装脚本将自动创建独立系统用户并接管数据/日志/附件目录权限。"
read -r -p "  请输入专用用户名 [默认 ${DEFAULT_USER}]: " INPUT_USER
SERVICE_USER="${INPUT_USER:-$DEFAULT_USER}"
if ! [[ "$SERVICE_USER" =~ ^[a-z_][a-z0-9_-]{0,31}$ ]]; then
  err "用户名格式无效：$SERVICE_USER"
  exit 1
fi
echo ""

# 【3/5】Web 访问端口与监听地址
echo "【3/5】Web 访问端口与监听地址"
DEFAULT_PORT=$([ "$INSTALL_MODE" = "systemd" ] && echo "8080" || echo "80")
while true; do
  read -r -p "  请输入监听端口 [默认 ${DEFAULT_PORT}]: " INPUT_PORT
  HTTP_PORT="${INPUT_PORT:-$DEFAULT_PORT}"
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
echo "  监听范围：1) 0.0.0.0（公网/局域网直连，默认）  2) 127.0.0.1（仅本机，配合反代 HTTPS）"
read -r -p "  请选择 [1/2，默认 1]: " BIND_CHOICE
HTTP_BIND=$([ "${BIND_CHOICE:-1}" = "2" ] && echo "127.0.0.1" || echo "0.0.0.0")
echo ""

# 【4/5】数据库引擎选择（SQLite / 内置 MySQL 8 / 外部 MySQL 8）
echo "【4/5】选择数据库引擎（安装后也可在网页后台一键切换/迁移）"
if [ "$INSTALL_MODE" = "docker" ]; then
  echo "  1) 内置 MySQL 8 容器（推荐，适合多人并发与正式运营）"
  echo "  2) SQLite 单文件库（零数据库容器，内存极低，适合轻量/离线）"
  echo "  3) 连接外部已有 MySQL 8 数据库"
  read -r -p "  请选择 [1/2/3，默认 1]: " DB_CHOICE
  case "${DB_CHOICE:-1}" in
    2) DB_MODE="sqlite" ;;
    3) DB_MODE="external" ;;
    *) DB_MODE="bundled" ;;
  esac
else
  echo "  1) SQLite 单文件库（推荐，零依赖开箱即用，备份只需复制单文件）"
  echo "  2) 连接外部已有 MySQL 8 数据库"
  read -r -p "  请选择 [1/2，默认 1]: " DB_CHOICE
  DB_MODE=$([ "${DB_CHOICE:-1}" = "2" ] && echo "external" || echo "sqlite")
fi

DB_URL_VALUE=""
if [ "$DB_MODE" = "sqlite" ]; then
  DB_HOST=""
  DB_PORT=""
  DB_NAME="hdqn.db"
  DB_USER=""
  DB_PASSWORD=""
  DB_USE_SSL="false"
  MYSQL_ROOT_PASSWORD="$(rand_secret)"
  if [ "$INSTALL_MODE" = "docker" ]; then
    DB_URL_VALUE="jdbc:sqlite:/app/data/hdqn.db"
  else
    DB_URL_VALUE="jdbc:sqlite:${INSTALL_DIR}/data/hdqn.db"
  fi
elif [ "$DB_MODE" = "external" ]; then
  read -r -p "  MySQL 主机地址 [默认 127.0.0.1]: " DB_HOST; DB_HOST="${DB_HOST:-127.0.0.1}"
  read -r -p "  MySQL 端口 [默认 3306]: " DB_PORT; DB_PORT="${DB_PORT:-3306}"
  read -r -p "  数据库名 [默认 hdqn]: " DB_NAME; DB_NAME="${DB_NAME:-hdqn}"
  read -r -p "  数据库用户名 [默认 hdqn]: " DB_USER; DB_USER="${DB_USER:-hdqn}"
  read -r -s -p "  数据库密码: " DB_PASSWORD; echo ""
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

# 【5/5】JVM 内存档位
REC_TIER="$(detect_mem_tier)"
echo "【5/5】JVM 内存档位（已按本机内存 ${MEM_MB} MB 推荐档位 ${REC_TIER}）"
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
ensure_service_user "$SERVICE_USER" "$INSTALL_MODE"
$SUDO mkdir -p "$INSTALL_DIR/data/backups" "$INSTALL_DIR/uploads" "$INSTALL_DIR/logs" "$INSTALL_DIR/deploy/backups"

# 保存安装元信息供 hdqn CLI 读取
$SUDO tee "$INSTALL_DIR/deploy/install.conf" >/dev/null <<EOF
INSTALL_MODE=${INSTALL_MODE}
DB_MODE=${DB_MODE}
SERVICE_USER=${SERVICE_USER}
OFFLINE_BUNDLE=${OFFLINE_BUNDLE}
INSTALL_DIR=${INSTALL_DIR}
REPO_URL=${REPO_URL}
REPO_BRANCH=${REPO_BRANCH}
GITHUB_REPO=${GITHUB_REPO}
HTTP_BIND=${HTTP_BIND}
HTTP_PORT=${HTTP_PORT}
EOF
$SUDO chmod 644 "$INSTALL_DIR/deploy/install.conf"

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
DB_URL=${DB_URL_VALUE}
MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PASSWORD}

APP_PASSWORD=${APP_PASSWORD}
APP_SECRET=${APP_SECRET}
APP_COOKIE_SECURE=auto
APP_SEED_DICTS=true
APP_AUTO_CREATE_ADMIN=false

JAVA_OPTS="${JAVA_OPTS}"
EOF
  $SUDO chmod 600 "$ENV_FILE"
  $SUDO chown "${SERVICE_USER}:${SERVICE_USER}" "$INSTALL_DIR/data" "$INSTALL_DIR/uploads" "$INSTALL_DIR/logs" "$INSTALL_DIR/deploy/backups"

  COMPOSE_ARGS=(-f "$INSTALL_DIR/deploy/docker-compose.yml")
  if [ "$OFFLINE_BUNDLE" = true ] && [ -f "$INSTALL_DIR/deploy/docker-compose.offline.yml" ]; then
    COMPOSE_ARGS=(-f "$INSTALL_DIR/deploy/docker-compose.offline.yml")
  fi
  if [ "$DB_MODE" = "sqlite" ]; then
    COMPOSE_ARGS+=(-f "$INSTALL_DIR/deploy/docker-compose.sqlite.yml")
  elif [ "$DB_MODE" = "external" ]; then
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
  if [ "$OFFLINE_BUNDLE" = false ] && [ ! -f "$INSTALL_DIR/hdqn-platform.jar" ]; then
    if [ "$HAS_NODE" = false ]; then
      err "在线 systemd 源码编译需要 Node.js 20+ 与 JDK 17；推荐选择 Docker 模式或下载离线完整包"
      exit 1
    fi
    info "正在编译前端与后端单 JAR..."
    (cd "$INSTALL_DIR" && bash tools/build-all.sh)
    $SUDO cp "$INSTALL_DIR/backend/target/hdqn-platform.jar" "$INSTALL_DIR/hdqn-platform.jar"
  fi

  SYS_ENV="$INSTALL_DIR/hdqn-platform.env"
  {
    echo "PORT=${HTTP_PORT}"
    echo "HOST=${HTTP_BIND}"
    echo "APP_TZ=Asia/Shanghai"
    if [ "$DB_MODE" = "sqlite" ]; then
      echo "DB_URL=${DB_URL_VALUE}"
      echo "DB_USER="
      echo "DB_PASSWORD="
    else
      echo "DB_HOST=${DB_HOST}"
      echo "DB_PORT=${DB_PORT}"
      echo "DB_NAME=${DB_NAME}"
      echo "DB_USER=${DB_USER}"
      echo "DB_PASSWORD=${DB_PASSWORD}"
      echo "DB_USE_SSL=${DB_USE_SSL}"
    fi
    echo "APP_SECRET=${APP_SECRET}"
    echo "APP_COOKIE_SECURE=auto"
    echo "APP_SEED_DICTS=true"
    echo "APP_AUTO_CREATE_ADMIN=false"
    echo "APP_DATA_DIR=${INSTALL_DIR}/data"
    echo "UPLOAD_DIR=${INSTALL_DIR}/uploads"
    echo "JAVA_OPTS=\"${JAVA_OPTS}\""
  } | $SUDO tee "$SYS_ENV" >/dev/null
  $SUDO chmod 600 "$SYS_ENV"
  $SUDO chown -R "${SERVICE_USER}:${SERVICE_USER}" "$INSTALL_DIR/data" "$INSTALL_DIR/uploads" "$INSTALL_DIR/logs" "$INSTALL_DIR/deploy/backups" "$SYS_ENV"

  $SUDO tee /etc/systemd/system/hdqn-platform.service >/dev/null <<EOF
[Unit]
Description=HENU Youth Media Platform (HDQN)
After=network.target mysql.service

[Service]
Type=simple
User=${SERVICE_USER}
Group=${SERVICE_USER}
WorkingDirectory=${INSTALL_DIR}
EnvironmentFile=${SYS_ENV}
ExecStart=/bin/sh -c 'exec ${JAVA_BIN} \${JAVA_OPTS:--Xms256m -Xmx512m -XX:+UseG1GC} -jar ${INSTALL_DIR}/hdqn-platform.jar'
Restart=always
RestartSec=5
SuccessExitStatus=143

[Install]
WantedBy=multi-user.target
EOF
  $SUDO systemctl daemon-reload
  $SUDO systemctl enable --now hdqn-platform.service
fi

CHECK_HOST=$([ "$HTTP_BIND" = "0.0.0.0" ] && echo "127.0.0.1" || echo "$HTTP_BIND")
info "正在等待平台健康检查就绪..."
READY=false
for _ in $(seq 1 55); do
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
echo -e "  ${BOLD}运行模式${NC}：${INSTALL_MODE}   |   ${BOLD}数据库${NC}：${DB_MODE}   |   ${BOLD}专用用户${NC}：${SERVICE_USER}"
echo -e "  ${BOLD}公开门户首页${NC}：http://${PUBLIC_IP}:${HTTP_PORT}/"
echo -e "  ${BOLD}首次初始化向导${NC}：http://${PUBLIC_IP}:${HTTP_PORT}/app/"
echo -e "  （首次打开 /app/ 将自动进入网页初始化向导，设置管理员账号、站点名称与外观）"
echo ""
echo -e "  ${BOLD}运维管理命令${NC}：在终端输入 ${GREEN}hdqn${NC} 打开交互式管理菜单"
echo -e "  常用子命令：hdqn status | hdqn restart | hdqn update | hdqn backup | hdqn migrate-db | hdqn migrate-server"
echo -e "${GREEN}${BOLD}================================================================${NC}"
