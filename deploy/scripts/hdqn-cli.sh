#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
#  hdqn — HDQN 综合管理平台交互式运维管理控制台
#  安装位置：/usr/local/bin/hdqn -> /opt/hdqn/deploy/scripts/hdqn-cli.sh
# ==============================================================================

REAL_PATH="$(readlink -f "$0" 2>/dev/null || echo "$0")"
DEPLOY_DIR="$(cd "$(dirname "$REAL_PATH")/.." && pwd)"
ROOT_DIR="$(cd "$DEPLOY_DIR/.." && pwd)"
CONF_FILE="$DEPLOY_DIR/install.conf"
BACKUP_DIR="$DEPLOY_DIR/backups"

INSTALL_MODE="docker"
DB_MODE="bundled"
SERVICE_USER="hdqn"
OFFLINE_BUNDLE="false"
INSTALL_DIR="$ROOT_DIR"
REPO_URL="https://github.com/AimeeAngelia/hdqn.git"
REPO_BRANCH="main"
GITHUB_REPO="AimeeAngelia/hdqn"
HTTP_BIND="0.0.0.0"
HTTP_PORT="80"

if [ -r "$CONF_FILE" ]; then
  # shellcheck disable=SC1090
  source "$CONF_FILE"
elif [ -f "$CONF_FILE" ] && [ -n "$SUDO" ]; then
  # shellcheck disable=SC1090
  source <($SUDO cat "$CONF_FILE")
fi

ENV_FILE="$INSTALL_DIR/deploy/.env"
SYS_ENV="$INSTALL_DIR/hdqn-platform.env"

GREEN='\033[0;32m'
BLUE='\033[0;34m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
BOLD='\033[1m'
NC='\033[0m'

SUDO=""
if [ "$(id -u)" -ne 0 ] && command -v sudo >/dev/null 2>&1; then
  SUDO="sudo"
fi

info() { echo -e "${BLUE}[INFO]${NC} $*"; }
ok()   { echo -e "${GREEN}[OK]${NC} $*"; }
warn() { echo -e "${YELLOW}[WARN]${NC} $*"; }
err()  { echo -e "${RED}[ERROR]${NC} $*" >&2; }

compose_cmd() {
  local args=(-f "$INSTALL_DIR/deploy/docker-compose.yml")
  if [ "${OFFLINE_BUNDLE:-false}" = "true" ] && [ -f "$INSTALL_DIR/deploy/docker-compose.offline.yml" ]; then
    args=(-f "$INSTALL_DIR/deploy/docker-compose.offline.yml")
  fi
  if [ "${DB_MODE:-bundled}" = "sqlite" ] && [ -f "$INSTALL_DIR/deploy/docker-compose.sqlite.yml" ]; then
    args+=(-f "$INSTALL_DIR/deploy/docker-compose.sqlite.yml")
  elif [ "${DB_MODE:-bundled}" = "external" ] && [ -f "$INSTALL_DIR/deploy/docker-compose.external-db.yml" ]; then
    args+=(-f "$INSTALL_DIR/deploy/docker-compose.external-db.yml")
  fi
  if [ -r "$ENV_FILE" ] && docker info >/dev/null 2>&1; then
    docker compose --env-file "$ENV_FILE" "${args[@]}" "$@"
  else
    $SUDO docker compose --env-file "$ENV_FILE" "${args[@]}" "$@"
  fi
}

load_env() {
  if [ "$INSTALL_MODE" = "docker" ] && [ -f "$ENV_FILE" ]; then
    set -a
    if [ -r "$ENV_FILE" ]; then
      # shellcheck disable=SC1090
      source "$ENV_FILE"
    elif [ -n "$SUDO" ]; then
      # shellcheck disable=SC1090
      source <($SUDO cat "$ENV_FILE")
    fi
    set +a
  elif [ "$INSTALL_MODE" = "systemd" ] && [ -f "$SYS_ENV" ]; then
    set -a
    if [ -r "$SYS_ENV" ]; then
      # shellcheck disable=SC1090
      source "$SYS_ENV"
    elif [ -n "$SUDO" ]; then
      # shellcheck disable=SC1090
      source <($SUDO cat "$SYS_ENV")
    fi
    set +a
    HTTP_PORT="${PORT:-8080}"
    HTTP_BIND="${HOST:-0.0.0.0}"
  fi
}

check_host() {
  load_env
  if [ "${HTTP_BIND:-0.0.0.0}" = "0.0.0.0" ] || [ "${HTTP_BIND:-0.0.0.0}" = "::" ]; then
    echo "127.0.0.1"
  else
    echo "${HTTP_BIND}"
  fi
}

service_state() {
  if [ "$INSTALL_MODE" = "docker" ]; then
    local running
    running="$(compose_cmd ps --status running --services 2>/dev/null || true)"
    if echo "$running" | grep -q '^backend$'; then
      echo -e "${GREEN}运行中${NC}"
    else
      echo -e "${RED}已停止${NC}"
    fi
  else
    if systemctl is-active --quiet hdqn-platform.service 2>/dev/null; then
      echo -e "${GREEN}运行中${NC}"
    else
      echo -e "${RED}已停止${NC}"
    fi
  fi
}

update_env_kv() {
  local file="$1" key="$2" value="$3"
  if $SUDO grep -q "^${key}=" "$file" 2>/dev/null; then
    $SUDO sed -i "s|^${key}=.*|${key}=${value}|" "$file"
  else
    echo "${key}=${value}" | $SUDO tee -a "$file" >/dev/null
  fi
}

cmd_start() {
  info "正在启动 HDQN 服务 ($INSTALL_MODE)..."
  if [ "$INSTALL_MODE" = "docker" ]; then
    compose_cmd up -d
  else
    $SUDO systemctl start hdqn-platform.service
  fi
  ok "启动完成"
}

cmd_stop() {
  info "正在停止 HDQN 服务 ($INSTALL_MODE)..."
  if [ "$INSTALL_MODE" = "docker" ]; then
    compose_cmd stop
  else
    $SUDO systemctl stop hdqn-platform.service
  fi
  ok "已停止"
}

cmd_restart() {
  info "正在重启 HDQN 服务 ($INSTALL_MODE)..."
  if [ "$INSTALL_MODE" = "docker" ]; then
    compose_cmd restart backend nginx || compose_cmd up -d
  else
    $SUDO systemctl restart hdqn-platform.service
  fi
  ok "重启完成"
}

cmd_status() {
  load_env
  echo -e "${BOLD}运行模式：${NC}${INSTALL_MODE}   |   ${BOLD}数据库：${NC}${DB_MODE}   |   ${BOLD}运行用户：${NC}${SERVICE_USER:-hdqn}"
  echo -e "${BOLD}监听地址：${NC}${HTTP_BIND:-0.0.0.0}:${HTTP_PORT:-80}"
  if [ "$INSTALL_MODE" = "docker" ]; then
    compose_cmd ps
  else
    systemctl status hdqn-platform.service --no-pager || true
  fi
  echo ""
  local h resp
  h="$(check_host)"
  resp="$(curl -fsS --max-time 5 "http://${h}:${HTTP_PORT:-80}/api/v1/health" 2>/dev/null || true)"
  if echo "$resp" | grep -q '"UP"'; then
    ok "健康检查正常：$resp"
  else
    warn "健康检查暂未就绪（http://${h}:${HTTP_PORT:-80}/api/v1/health）"
  fi
}

cmd_logs() {
  if [ "$INSTALL_MODE" = "docker" ]; then
    compose_cmd logs -f --tail=120 backend nginx
  else
    $SUDO journalctl -u hdqn-platform.service -f -n 120
  fi
}

cmd_config() {
  load_env
  echo -e "${BOLD}修改运行配置（直接回车保留原值）${NC}"
  read -r -p "  Web 端口 [${HTTP_PORT:-80}]: " new_port
  read -r -p "  监听地址 [${HTTP_BIND:-0.0.0.0}]: " new_bind
  read -r -p "  Cookie 策略 (auto/always/never) [${APP_COOKIE_SECURE:-auto}]: " new_cookie
  read -r -p "  JVM 内存参数 [${JAVA_OPTS:--Xms256m -Xmx512m -XX:+UseG1GC}]: " new_jvm

  new_port="${new_port:-${HTTP_PORT:-80}}"
  new_bind="${new_bind:-${HTTP_BIND:-0.0.0.0}}"
  new_cookie="${new_cookie:-${APP_COOKIE_SECURE:-auto}}"
  new_jvm="${new_jvm:-${JAVA_OPTS:--Xms256m -Xmx512m -XX:+UseG1GC}}"

  if [ "$INSTALL_MODE" = "docker" ]; then
    update_env_kv "$ENV_FILE" "HTTP_PORT" "$new_port"
    update_env_kv "$ENV_FILE" "HTTP_BIND" "$new_bind"
    update_env_kv "$ENV_FILE" "APP_COOKIE_SECURE" "$new_cookie"
    update_env_kv "$ENV_FILE" "JAVA_OPTS" "\"${new_jvm}\""
    compose_cmd up -d
  else
    update_env_kv "$SYS_ENV" "PORT" "$new_port"
    update_env_kv "$SYS_ENV" "HOST" "$new_bind"
    update_env_kv "$SYS_ENV" "APP_COOKIE_SECURE" "$new_cookie"
    update_env_kv "$SYS_ENV" "JAVA_OPTS" "\"${new_jvm}\""
    $SUDO systemctl restart hdqn-platform.service
  fi
  [ -f "$CONF_FILE" ] && update_env_kv "$CONF_FILE" "HTTP_PORT" "$new_port"
  [ -f "$CONF_FILE" ] && update_env_kv "$CONF_FILE" "HTTP_BIND" "$new_bind"
  ok "配置已更新并重启生效"
}

cmd_backup() {
  load_env
  $SUDO mkdir -p "$BACKUP_DIR"
  local stamp out_tar tmp_stage
  stamp="$(date +%Y%m%d-%H%M%S)"
  out_tar="$BACKUP_DIR/hdqn-backup-${stamp}.tar.gz"
  tmp_stage="$(mktemp -d)"

  if [ "$DB_MODE" = "sqlite" ]; then
    info "正在备份 SQLite 单文件数据库与附件..."
    if [ "$INSTALL_MODE" = "docker" ]; then
      $SUDO docker cp hdqn-backend:/app/data "$tmp_stage/data" 2>/dev/null || mkdir -p "$tmp_stage/data"
      $SUDO docker cp hdqn-backend:/app/uploads "$tmp_stage/uploads" 2>/dev/null || mkdir -p "$tmp_stage/uploads"
    else
      $SUDO cp -a "$INSTALL_DIR/data" "$tmp_stage/data" 2>/dev/null || mkdir -p "$tmp_stage/data"
      $SUDO cp -a "$INSTALL_DIR/uploads" "$tmp_stage/uploads" 2>/dev/null || mkdir -p "$tmp_stage/uploads"
    fi
  else
    info "正在导出 MySQL 数据库..."
    if [ "$INSTALL_MODE" = "docker" ] && [ "$DB_MODE" = "bundled" ]; then
      $SUDO docker exec hdqn-mysql mysqldump --no-tablespaces -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" \
        --single-transaction --routines --triggers "${DB_NAME:-hdqn}" > "$tmp_stage/database.sql"
    else
      mysqldump --no-tablespaces -h"${DB_HOST:-127.0.0.1}" -P"${DB_PORT:-3306}" -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" \
        --single-transaction --routines --triggers "${DB_NAME:-hdqn}" > "$tmp_stage/database.sql"
    fi
    if [ "$INSTALL_MODE" = "docker" ]; then
      $SUDO docker cp hdqn-backend:/app/uploads "$tmp_stage/uploads" 2>/dev/null || mkdir -p "$tmp_stage/uploads"
      $SUDO docker cp hdqn-backend:/app/data "$tmp_stage/data" 2>/dev/null || mkdir -p "$tmp_stage/data"
    else
      $SUDO cp -a "$INSTALL_DIR/uploads" "$tmp_stage/uploads" 2>/dev/null || mkdir -p "$tmp_stage/uploads"
      $SUDO cp -a "$INSTALL_DIR/data" "$tmp_stage/data" 2>/dev/null || mkdir -p "$tmp_stage/data"
    fi
  fi

  $SUDO tar -czf "$out_tar" -C "$tmp_stage" .
  $SUDO rm -rf "$tmp_stage"
  ok "备份成功：$out_tar ($(du -h "$out_tar" | cut -f1))"
}

cmd_restore() {
  load_env
  echo -e "${BOLD}可用备份列表（${BACKUP_DIR}）：${NC}"
  ls -lh "$BACKUP_DIR" 2>/dev/null || { warn "暂无备份文件"; return 1; }
  echo ""
  read -r -p "请输入要恢复的备份文件完整路径: " target
  [ -f "$target" ] || { err "文件不存在：$target"; return 1; }
  read -r -p "⚠️ 恢复将覆盖当前数据，确认继续？[y/N]: " yn
  [[ "${yn:-N}" =~ ^[Yy]$ ]] || return 0

  local tmp_dir
  tmp_dir="$(mktemp -d)"
  if [[ "$target" == *.sql.gz ]]; then
    gunzip -c "$target" > "$tmp_dir/database.sql"
  elif [[ "$target" == *.sql ]]; then
    cp "$target" "$tmp_dir/database.sql"
  else
    tar -xzf "$target" -C "$tmp_dir"
  fi

  if [ -d "$tmp_dir/data" ]; then
    if [ "$INSTALL_MODE" = "docker" ]; then
      $SUDO docker cp "$tmp_dir/data/." hdqn-backend:/app/data/ 2>/dev/null || true
    else
      $SUDO cp -a "$tmp_dir/data/." "$INSTALL_DIR/data/"
      $SUDO chown -R "${SERVICE_USER}:${SERVICE_USER}" "$INSTALL_DIR/data"
    fi
  fi

  if [ -f "$tmp_dir/database.sql" ] && [ "$DB_MODE" != "sqlite" ]; then
    info "正在导入 MySQL 数据库..."
    if [ "$INSTALL_MODE" = "docker" ] && [ "$DB_MODE" = "bundled" ]; then
      $SUDO docker exec -i hdqn-mysql mysql -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" "${DB_NAME:-hdqn}" < "$tmp_dir/database.sql"
    else
      mysql -h"${DB_HOST:-127.0.0.1}" -P"${DB_PORT:-3306}" -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" "${DB_NAME:-hdqn}" < "$tmp_dir/database.sql"
    fi
  fi

  if [ -d "$tmp_dir/uploads" ]; then
    if [ "$INSTALL_MODE" = "docker" ]; then
      $SUDO docker cp "$tmp_dir/uploads/." hdqn-backend:/app/uploads/ 2>/dev/null || true
    else
      $SUDO cp -a "$tmp_dir/uploads/." "$INSTALL_DIR/uploads/"
      $SUDO chown -R "${SERVICE_USER}:${SERVICE_USER}" "$INSTALL_DIR/uploads"
    fi
  fi
  rm -rf "$tmp_dir"
  cmd_restart
  ok "数据恢复完成！"
}

cmd_update() {
  info "更新前自动执行一次备份..."
  cmd_backup || warn "自动备份失败，请确认是否继续"

  if [ -n "${GITHUB_REPO:-}" ]; then
    local dl_url="https://github.com/${GITHUB_REPO}/releases/latest/download/hdqn-release-linux-amd64.tar.gz"
    local tmpdir ok_dl src
    tmpdir="$(mktemp -d)"
    ok_dl=false
    for prefix in "https://ghfast.top/" "https://gh-proxy.com/" ""; do
      info "正在下载预构建发布包：${prefix}${dl_url}"
      if curl -fL --connect-timeout 10 --max-time 300 "${prefix}${dl_url}" -o "$tmpdir/release.tar.gz"; then
        ok_dl=true
        break
      fi
      warn "该节点下载失败，尝试下一个镜像..."
    done
    if [ "$ok_dl" != true ]; then
      err "下载预构建发布包失败：$dl_url"
      rm -rf "$tmpdir"
      return 1
    fi
    tar -xzf "$tmpdir/release.tar.gz" -C "$tmpdir"
    src="$(find "$tmpdir" -maxdepth 2 -name hdqn-platform.jar -printf '%h\n' | head -n1)"
    if [ -z "$src" ]; then
      err "发布包内未找到 hdqn-platform.jar"
      rm -rf "$tmpdir"
      return 1
    fi
    $SUDO cp -a "$src/." "$INSTALL_DIR/"
    rm -rf "$tmpdir"
    $SUDO sed -i 's/\r$//' "$INSTALL_DIR/install.sh" "$INSTALL_DIR/deploy/scripts"/*.sh "$INSTALL_DIR/tools"/*.sh 2>/dev/null || true
    $SUDO chmod +x "$INSTALL_DIR/install.sh" "$INSTALL_DIR/deploy/scripts"/*.sh "$INSTALL_DIR/tools"/*.sh 2>/dev/null || true
    $SUDO ln -sf "$INSTALL_DIR/deploy/scripts/hdqn-cli.sh" /usr/local/bin/hdqn

    if [ "$INSTALL_MODE" = "docker" ]; then
      OFFLINE_BUNDLE="true"
      [ -f "$CONF_FILE" ] && update_env_kv "$CONF_FILE" "OFFLINE_BUNDLE" "true"
      compose_cmd up -d
    else
      $SUDO systemctl restart hdqn-platform.service
    fi
    ok "在线预构建更新完成！"
    cmd_status
    return 0
  fi

  info "正在拉取最新代码 ($REPO_BRANCH)..."
  if [ -d "$INSTALL_DIR/.git" ]; then
    git -C "$INSTALL_DIR" fetch --depth 1 origin "$REPO_BRANCH"
    git -C "$INSTALL_DIR" reset --hard "origin/$REPO_BRANCH"
  else
    local tmpdir
    tmpdir="$(mktemp -d)"
    git clone --depth 1 --branch "$REPO_BRANCH" "$REPO_URL" "$tmpdir/hdqn"
    $SUDO cp -a "$tmpdir/hdqn/." "$INSTALL_DIR/"
    rm -rf "$tmpdir"
  fi
  $SUDO sed -i 's/\r$//' "$INSTALL_DIR/install.sh" "$INSTALL_DIR/backend/mvnw" "$INSTALL_DIR/deploy/scripts"/*.sh "$INSTALL_DIR/tools"/*.sh 2>/dev/null || true
  $SUDO chmod +x "$INSTALL_DIR/install.sh" "$INSTALL_DIR/backend/mvnw" "$INSTALL_DIR/deploy/scripts"/*.sh "$INSTALL_DIR/tools"/*.sh 2>/dev/null || true

  if [ "$INSTALL_MODE" = "docker" ]; then
    update_env_kv "$CONF_FILE" "OFFLINE_BUNDLE" "false"
    OFFLINE_BUNDLE="false"
    compose_cmd up -d --build backend nginx
  else
    (cd "$INSTALL_DIR" && bash tools/build-all.sh)
    $SUDO cp "$INSTALL_DIR/backend/target/hdqn-platform.jar" "$INSTALL_DIR/hdqn-platform.jar"
    $SUDO systemctl restart hdqn-platform.service
  fi
  ok "在线更新完成！"
  cmd_status
}

cmd_update_offline() {
  read -r -p "请输入离线安装包 .tar.gz 路径: " pkg
  [ -f "$pkg" ] || { err "文件不存在：$pkg"; return 1; }
  cmd_backup || warn "自动备份失败，继续更新"
  local tmp_dir
  tmp_dir="$(mktemp -d)"
  tar -xzf "$pkg" -C "$tmp_dir"
  local src="$tmp_dir"
  [ -f "$src/offline-manifest.json" ] || src="$(find "$tmp_dir" -maxdepth 2 -name offline-manifest.json -printf '%h\n' | head -n1)"
  [ -n "$src" ] && [ -f "$src/hdqn-platform.jar" ] || { err "无效的离线安装包"; rm -rf "$tmp_dir"; return 1; }
  $SUDO cp -a "$src/." "$INSTALL_DIR/"
  if [ "$INSTALL_MODE" = "docker" ]; then
    if [ -d "$src/images" ]; then
      for tf in "$src/images"/*.tar "$src/images"/*.tar.gz; do
        [ -f "$tf" ] && $SUDO docker load -i "$tf"
      done
    fi
    OFFLINE_BUNDLE="true"
    update_env_kv "$CONF_FILE" "OFFLINE_BUNDLE" "true"
    compose_cmd up -d
  else
    $SUDO systemctl restart hdqn-platform.service
  fi
  rm -rf "$tmp_dir"
  ok "离线更新完成！"
}

cmd_migrate_db() {
  load_env
  echo -e "${BOLD}切换 / 迁移数据库（推荐优先在网页「系统设置与运维 → 数据库管理与切换」无依赖一键迁移）${NC}"
  echo "  1) 切换到外部 MySQL 8 数据库"
  echo "  2) 切换到 SQLite 单文件数据库"
  read -r -p "请选择 [1/2]: " db_opt
  if [ "$db_opt" = "2" ]; then
    if [ "$INSTALL_MODE" = "docker" ]; then
      update_env_kv "$ENV_FILE" "DB_URL" "jdbc:sqlite:/app/data/hdqn.db"
      update_env_kv "$CONF_FILE" "DB_MODE" "sqlite"
      DB_MODE="sqlite"
      $SUDO docker exec hdqn-backend rm -f /app/data/db-override.properties 2>/dev/null || true
      compose_cmd up -d
    else
      update_env_kv "$SYS_ENV" "DB_URL" "jdbc:sqlite:${INSTALL_DIR}/data/hdqn.db"
      update_env_kv "$CONF_FILE" "DB_MODE" "sqlite"
      DB_MODE="sqlite"
      $SUDO rm -f "$INSTALL_DIR/data/db-override.properties"
      $SUDO systemctl restart hdqn-platform.service
    fi
    ok "已切换至 SQLite 单文件库并重启（如需迁移旧数据请先用网页端导出 ZIP 备份再恢复）"
    return 0
  fi

  read -r -p "  目标 MySQL 主机: " t_host
  read -r -p "  目标端口 [3306]: " t_port; t_port="${t_port:-3306}"
  read -r -p "  目标库名 [hdqn]: " t_db; t_db="${t_db:-hdqn}"
  read -r -p "  用户名: " t_user
  read -r -s -p "  密码: " t_pass; echo ""
  read -r -p "  是否同时把当前 MySQL 数据迁移到新库？[Y/n]: " do_mig

  if ! command -v mysql >/dev/null 2>&1; then
    warn "宿主机未安装 mysql-client，请在网页「平台总控台 → 系统设置与运维」执行无依赖迁移！"
    return 1
  fi
  info "测试目标 MySQL 连接..."
  mysql -h"$t_host" -P"$t_port" -u"$t_user" -p"$t_pass" -e "SELECT VERSION();" "$t_db" || { err "连接失败"; return 1; }

  if [[ ! "${do_mig:-Y}" =~ ^[Nn]$ ]] && [ "$DB_MODE" != "sqlite" ]; then
    local dump_file
    dump_file="$(mktemp /tmp/hdqn-mig-XXXXXX.sql)"
    if [ "$INSTALL_MODE" = "docker" ] && [ "$DB_MODE" = "bundled" ]; then
      $SUDO docker exec hdqn-mysql mysqldump --no-tablespaces -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" \
        --single-transaction --routines --triggers "${DB_NAME:-hdqn}" > "$dump_file"
    else
      mysqldump --no-tablespaces -h"${DB_HOST:-127.0.0.1}" -P"${DB_PORT:-3306}" -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" \
        --single-transaction --routines --triggers "${DB_NAME:-hdqn}" > "$dump_file"
    fi
    mysql -h"$t_host" -P"$t_port" -u"$t_user" -p"$t_pass" "$t_db" < "$dump_file"
    rm -f "$dump_file"
    ok "数据迁移完成"
  fi

  if [ "$INSTALL_MODE" = "docker" ]; then
    update_env_kv "$ENV_FILE" "DB_URL" ""
    update_env_kv "$ENV_FILE" "DB_HOST" "$t_host"
    update_env_kv "$ENV_FILE" "DB_PORT" "$t_port"
    update_env_kv "$ENV_FILE" "DB_NAME" "$t_db"
    update_env_kv "$ENV_FILE" "DB_USER" "$t_user"
    update_env_kv "$ENV_FILE" "DB_PASSWORD" "$t_pass"
    update_env_kv "$CONF_FILE" "DB_MODE" "external"
    DB_MODE="external"
    $SUDO docker exec hdqn-backend rm -f /app/data/db-override.properties 2>/dev/null || true
    compose_cmd up -d
  else
    $SUDO sed -i '/^DB_URL=/d' "$SYS_ENV"
    update_env_kv "$SYS_ENV" "DB_HOST" "$t_host"
    update_env_kv "$SYS_ENV" "DB_PORT" "$t_port"
    update_env_kv "$SYS_ENV" "DB_NAME" "$t_db"
    update_env_kv "$SYS_ENV" "DB_USER" "$t_user"
    update_env_kv "$SYS_ENV" "DB_PASSWORD" "$t_pass"
    update_env_kv "$CONF_FILE" "DB_MODE" "external"
    $SUDO rm -f "$INSTALL_DIR/data/db-override.properties"
    $SUDO systemctl restart hdqn-platform.service
  fi
  ok "数据库已切换并重启生效！"
}

cmd_migrate_server() {
  load_env
  local stamp bundle stage
  stamp="$(date +%Y%m%d-%H%M%S)"
  bundle="$BACKUP_DIR/hdqn-server-migration-${stamp}.tar.gz"
  stage="$(mktemp -d)"
  $SUDO mkdir -p "$BACKUP_DIR"

  info "正在打包整机迁移包（数据库 + 上传附件 + 数据目录 + 配置）..."
  if [ "$DB_MODE" != "sqlite" ]; then
    if [ "$INSTALL_MODE" = "docker" ] && [ "$DB_MODE" = "bundled" ]; then
      $SUDO docker exec hdqn-mysql mysqldump --no-tablespaces -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" \
        --single-transaction --routines --triggers "${DB_NAME:-hdqn}" > "$stage/database.sql"
    else
      mysqldump --no-tablespaces -h"${DB_HOST:-127.0.0.1}" -P"${DB_PORT:-3306}" -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" \
        --single-transaction --routines --triggers "${DB_NAME:-hdqn}" > "$stage/database.sql"
    fi
  fi
  if [ "$INSTALL_MODE" = "docker" ]; then
    $SUDO docker cp hdqn-backend:/app/uploads "$stage/uploads" 2>/dev/null || mkdir -p "$stage/uploads"
    $SUDO docker cp hdqn-backend:/app/data "$stage/data" 2>/dev/null || mkdir -p "$stage/data"
    $SUDO cp "$ENV_FILE" "$stage/docker.env"
  else
    $SUDO cp -a "$INSTALL_DIR/uploads" "$stage/uploads" 2>/dev/null || mkdir -p "$stage/uploads"
    $SUDO cp -a "$INSTALL_DIR/data" "$stage/data" 2>/dev/null || mkdir -p "$stage/data"
    $SUDO cp "$SYS_ENV" "$stage/systemd.env"
  fi
  [ -f "$CONF_FILE" ] && $SUDO cp "$CONF_FILE" "$stage/install.conf"
  echo "{\"createdAt\":\"$(date -Iseconds)\",\"sourceMode\":\"${INSTALL_MODE}\",\"dbMode\":\"${DB_MODE}\"}" > "$stage/migration-manifest.json"
  $SUDO tar -czf "$bundle" -C "$stage" .
  $SUDO rm -rf "$stage"
  ok "整机迁移包已生成：$bundle ($(du -h "$bundle" | cut -f1))"

  read -r -p "是否立即通过 SCP 发送到目标服务器？[y/N]: " send_yn
  if [[ "${send_yn:-N}" =~ ^[Yy]$ ]]; then
    read -r -p "  目标 SSH 地址（如 ubuntu@1.2.3.4）: " target_ssh
    read -r -p "  目标 SSH 端口 [22]: " target_port; target_port="${target_port:-22}"
    read -r -p "  目标路径 [/tmp/]: " target_path; target_path="${target_path:-/tmp/}"
    scp -P "$target_port" "$bundle" "${target_ssh}:${target_path}"
    ok "发送完成！请在新服务器安装 HDQN 后执行：hdqn import-server ${target_path}$(basename "$bundle")"
  else
    echo "复制至新服务器并执行：hdqn import-server $(basename "$bundle")"
  fi
}

cmd_import_server() {
  local bundle="${1:-}"
  [ -z "$bundle" ] && read -r -p "请输入迁移包 .tar.gz 路径: " bundle
  [ -f "$bundle" ] || { err "文件不存在：$bundle"; return 1; }
  load_env
  local stage
  stage="$(mktemp -d)"
  tar -xzf "$bundle" -C "$stage"

  if [ -d "$stage/data" ]; then
    if [ "$INSTALL_MODE" = "docker" ]; then
      $SUDO docker cp "$stage/data/." hdqn-backend:/app/data/
      $SUDO docker exec hdqn-backend rm -f /app/data/db-override.properties 2>/dev/null || true
    else
      $SUDO cp -a "$stage/data/." "$INSTALL_DIR/data/"
      $SUDO rm -f "$INSTALL_DIR/data/db-override.properties"
      $SUDO chown -R "${SERVICE_USER}:${SERVICE_USER}" "$INSTALL_DIR/data"
    fi
  fi
  if [ -f "$stage/database.sql" ] && [ "$DB_MODE" != "sqlite" ]; then
    info "正在导入 MySQL 数据库..."
    if [ "$INSTALL_MODE" = "docker" ] && [ "$DB_MODE" = "bundled" ]; then
      $SUDO docker exec -i hdqn-mysql mysql -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" "${DB_NAME:-hdqn}" < "$stage/database.sql"
    else
      mysql -h"${DB_HOST:-127.0.0.1}" -P"${DB_PORT:-3306}" -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" "${DB_NAME:-hdqn}" < "$stage/database.sql"
    fi
  fi
  if [ -d "$stage/uploads" ]; then
    if [ "$INSTALL_MODE" = "docker" ]; then
      $SUDO docker cp "$stage/uploads/." hdqn-backend:/app/uploads/
    else
      $SUDO cp -a "$stage/uploads/." "$INSTALL_DIR/uploads/"
      $SUDO chown -R "${SERVICE_USER}:${SERVICE_USER}" "$INSTALL_DIR/uploads"
    fi
  fi
  rm -rf "$stage"
  cmd_restart
  ok "整机迁移导入完成！"
}

cmd_reset_admin() {
  echo "  1) 清除网页端数据库覆盖配置（db-override.properties），重启恢复默认库"
  echo "  2) 紧急重置指定管理员口令（自动适配 MySQL 与 SQLite）"
  read -r -p "请选择 [1/2]: " choice
  if [ "$choice" = "1" ]; then
    if [ "$INSTALL_MODE" = "docker" ]; then
      $SUDO docker exec hdqn-backend rm -f /app/data/db-override.properties 2>/dev/null || true
    else
      $SUDO rm -f "$INSTALL_DIR/data/db-override.properties"
    fi
    cmd_restart
    ok "已恢复默认数据库连接"
  elif [ "$choice" = "2" ]; then
    load_env
    read -r -p "  输入要重置的用户名 [admin]: " uname; uname="${uname:-admin}"
    read -r -s -p "  输入新口令（至少 8 位）: " newpass; echo ""
    [ "${#newpass}" -ge 8 ] || { err "口令至少 8 位"; return 1; }
    local hash=""
    if command -v htpasswd >/dev/null 2>&1; then
      hash="$(htpasswd -nbBC 10 "" "$newpass" | cut -d: -f2)"
    elif command -v python3 >/dev/null 2>&1 && python3 -c "import bcrypt" >/dev/null 2>&1; then
      hash="$(python3 -c "import bcrypt,sys; print(bcrypt.hashpw(sys.argv[1].encode(), bcrypt.gensalt()).decode())" "$newpass")"
    else
      err "需要安装 apache2-utils（htpasswd）或 python3-bcrypt 生成 BCrypt 哈希"
      return 1
    fi
    if [ "$DB_MODE" = "sqlite" ]; then
      local db_file="$INSTALL_DIR/data/hdqn.db"
      python3 -c "import sqlite3,sys; c=sqlite3.connect(sys.argv[1]); c.execute('UPDATE users SET password_hash=?, active=1 WHERE username=?',(sys.argv[2],sys.argv[3])); c.commit(); c.close()" "$db_file" "$hash" "$uname"
    else
      local sql="UPDATE users SET password_hash='${hash}', active=1 WHERE username='${uname}';"
      if [ "$INSTALL_MODE" = "docker" ] && [ "$DB_MODE" = "bundled" ]; then
        $SUDO docker exec hdqn-mysql mysql -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" "${DB_NAME:-hdqn}" -e "$sql"
      else
        mysql -h"${DB_HOST:-127.0.0.1}" -P"${DB_PORT:-3306}" -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" "${DB_NAME:-hdqn}" -e "$sql"
      fi
    fi
    ok "已重置账号 $uname 的登录口令"
  fi
}

cmd_cron_backup() {
  echo "  1) 开启每日凌晨 02:30 自动备份"
  echo "  2) 关闭自动备份定时任务"
  echo "  3) 运行环境与端口自检 (doctor)"
  read -r -p "请选择 [1/2/3]: " c
  case "$c" in
    1)
      local line="30 2 * * * /usr/local/bin/hdqn backup >> /var/log/hdqn-backup.log 2>&1"
      (crontab -l 2>/dev/null | grep -v '/usr/local/bin/hdqn backup'; echo "$line") | crontab -
      ok "已配置每日 02:30 自动备份"
      ;;
    2)
      (crontab -l 2>/dev/null | grep -v '/usr/local/bin/hdqn backup') | crontab - || true
      ok "已移除自动备份定时任务"
      ;;
    3) cmd_doctor ;;
  esac
}

cmd_doctor() {
  echo -e "${BOLD}=== HDQN 运行环境自检 ===${NC}"
  id "${SERVICE_USER:-hdqn}" 2>/dev/null || warn "未检测到专用系统用户 ${SERVICE_USER:-hdqn}"
  echo "--- 内存 ---"
  free -h || true
  echo "--- 磁盘 ---"
  df -h "$INSTALL_DIR" || true
  echo "--- 监听端口 ---"
  ss -tln 2>/dev/null | grep -E ":(80|443|${HTTP_PORT:-80}|3306)\b" || true
  echo "--- 服务健康 ---"
  cmd_status
}

cmd_uninstall() {
  read -r -p "⚠️ 确认卸载 HDQN 平台？[y/N]: " yn
  [[ "${yn:-N}" =~ ^[Yy]$ ]] || return 0
  read -r -p "是否同时删除数据库与上传附件数据卷？[y/N]: " del_data
  if [ "$INSTALL_MODE" = "docker" ]; then
    if [[ "${del_data:-N}" =~ ^[Yy]$ ]]; then
      compose_cmd down -v
    else
      compose_cmd down
    fi
  else
    $SUDO systemctl disable --now hdqn-platform.service || true
    $SUDO rm -f /etc/systemd/system/hdqn-platform.service
    $SUDO systemctl daemon-reload
  fi
  $SUDO rm -f /usr/local/bin/hdqn
  ok "卸载完成（备份位于 $BACKUP_DIR）"
}

show_menu() {
  load_env
  clear 2>/dev/null || true
  echo -e "${BOLD}${BLUE}╔══════════════════════════════════════════════════════╗${NC}"
  echo -e "${BOLD}${BLUE}║       HDQN 综合管理平台 · 运维管理控制台 (hdqn)      ║${NC}"
  echo -e "${BOLD}${BLUE}╚══════════════════════════════════════════════════════╝${NC}"
  echo -e "  模式：${BOLD}${INSTALL_MODE}${NC} / DB：${BOLD}${DB_MODE}${NC} / 用户：${BOLD}${SERVICE_USER:-hdqn}${NC} / 状态：$(service_state) / 端口：${BOLD}${HTTP_PORT:-80}${NC}"
  echo "  ──────────────────────────────────────────────────────"
  echo "   1. 启动服务                9. 立即备份数据库与附件"
  echo "   2. 停止服务               10. 从历史备份恢复数据"
  echo "   3. 重启服务               11. 切换 / 迁移数据库"
  echo "   4. 查看状态与健康检查     12. 打包迁移到另一台服务器"
  echo "   5. 查看实时日志           13. 导入整机迁移包"
  echo "   6. 修改端口/内存/Cookie   14. 重置管理员密码/恢复默认库"
  echo "   7. 在线一键更新最新版     15. 定时备份与环境自检"
  echo "   8. 从离线安装包更新       16. 卸载平台"
  echo "   0. 退出"
  echo "  ──────────────────────────────────────────────────────"
  read -r -p "请输入选项 [0-16]: " opt
  case "${opt:-}" in
    1) cmd_start ;;
    2) cmd_stop ;;
    3) cmd_restart ;;
    4) cmd_status ;;
    5) cmd_logs ;;
    6) cmd_config ;;
    7) cmd_update ;;
    8) cmd_update_offline ;;
    9) cmd_backup ;;
    10) cmd_restore ;;
    11) cmd_migrate_db ;;
    12) cmd_migrate_server ;;
    13) cmd_import_server ;;
    14) cmd_reset_admin ;;
    15) cmd_cron_backup ;;
    16) cmd_uninstall ;;
    0) exit 0 ;;
    *) warn "无效选项：$opt" ;;
  esac
}

case "${1:-}" in
  start)          cmd_start ;;
  stop)           cmd_stop ;;
  restart)        cmd_restart ;;
  status)         cmd_status ;;
  logs)           cmd_logs ;;
  config)         cmd_config ;;
  update)         cmd_update ;;
  update-offline) cmd_update_offline ;;
  backup)         cmd_backup ;;
  restore)        cmd_restore ;;
  migrate-db)     cmd_migrate_db ;;
  migrate-server) cmd_migrate_server ;;
  import-server)  cmd_import_server "${2:-}" ;;
  reset-admin)    cmd_reset_admin ;;
  cron-backup)    cmd_cron_backup ;;
  doctor)         cmd_doctor ;;
  uninstall)      cmd_uninstall ;;
  "")
    while true; do
      show_menu
      echo ""
      read -r -p "按回车返回主菜单..." _
    done
    ;;
  *)
    echo "用法：hdqn [start|stop|restart|status|logs|config|update|update-offline|backup|restore|migrate-db|migrate-server|import-server|reset-admin|cron-backup|doctor|uninstall]"
    exit 1
    ;;
esac
