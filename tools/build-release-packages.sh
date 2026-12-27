#!/usr/bin/env bash
set -euo pipefail

# 同时构建「在线模式安装包」与「离线完整版安装包」
# 用法：
#   bash tools/build-release-packages.sh [--version 2.0.0] [--github-repo owner/hdqn] [--with-jre] [--full-offline]

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="2.0.0"
GITHUB_REPO=""
WITH_JRE=false
FULL_OFFLINE=false

while [ $# -gt 0 ]; do
  case "$1" in
    --version)     VERSION="$2"; shift 2 ;;
    --github-repo) GITHUB_REPO="$2"; shift 2 ;;
    --with-jre)    WITH_JRE=true; shift ;;
    --full-offline) WITH_JRE=true; FULL_OFFLINE=true; shift ;;
    *) shift ;;
  esac
done

OUT_DIR="$ROOT/dist-release"
rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"

echo "==> [1/4] 构建前端 & 后端纯净生产单 JAR"
bash "$ROOT/tools/build-all.sh"

# 1. 在线模式预构建运行包（免服务器编译）
STAGE_ONLINE="$OUT_DIR/hdqn-release-linux-amd64"
mkdir -p "$STAGE_ONLINE/web"
cp "$ROOT/backend/target/hdqn-platform.jar" "$STAGE_ONLINE/hdqn-platform.jar"
cp -r "$ROOT/frontend/dist/"* "$STAGE_ONLINE/web/"
cp -r "$ROOT/deploy" "$STAGE_ONLINE/deploy"
rm -f "$STAGE_ONLINE/deploy/.env" "$STAGE_ONLINE/deploy/install.conf"
rm -rf "$STAGE_ONLINE/deploy/backups"
cp "$ROOT/install.sh" "$STAGE_ONLINE/install.sh"
cp "$ROOT/README.md" "$STAGE_ONLINE/README.md"
cp -r "$ROOT/docs" "$STAGE_ONLINE/docs"
sed -i 's/\r$//' "$STAGE_ONLINE/install.sh" "$STAGE_ONLINE/deploy/scripts"/*.sh
chmod +x "$STAGE_ONLINE/install.sh" "$STAGE_ONLINE/deploy/scripts"/*.sh
cat > "$STAGE_ONLINE/offline-manifest.json" <<EOF
{
  "name": "hdqn-platform",
  "version": "${VERSION}",
  "mode": "online-release",
  "withJre": false,
  "withDockerImages": false,
  "withDockerDebs": false
}
EOF
echo "==> [2/4] 生成在线预构建包 hdqn-release-linux-amd64.tar.gz"
tar -czf "$OUT_DIR/hdqn-release-linux-amd64.tar.gz" -C "$OUT_DIR" "hdqn-release-linux-amd64"
rm -rf "$STAGE_ONLINE"

# 2. 在线一键引导脚本 hdqn-online-install.sh
echo "==> [3/4] 生成在线一键引导脚本 hdqn-online-install.sh"
cat > "$OUT_DIR/hdqn-online-install.sh" <<EOF
#!/usr/bin/env bash
# HDQN 综合管理平台 · 在线模式一键安装引导脚本 (v${VERSION})
# 上传到 GitHub Release / 自有站点后，服务器端直接执行：
#   bash hdqn-online-install.sh
set -euo pipefail
export HDQN_GITHUB_REPO="\${HDQN_GITHUB_REPO:-${GITHUB_REPO}}"
export HDQN_RELEASE_VERSION="\${HDQN_RELEASE_VERSION:-latest}"
EOF
tail -n +3 "$ROOT/install.sh" >> "$OUT_DIR/hdqn-online-install.sh"
sed -i 's/\r$//' "$OUT_DIR/hdqn-online-install.sh"
chmod +x "$OUT_DIR/hdqn-online-install.sh"

# 3. 离线完整包
echo "==> [4/4] 生成离线完整安装包"
OFFLINE_ARGS=()
[ "$FULL_OFFLINE" = true ] && OFFLINE_ARGS+=(--full-offline)
[ "$FULL_OFFLINE" = false ] && [ "$WITH_JRE" = true ] && OFFLINE_ARGS+=(--with-jre)

# 复用离线打包逻辑（不重复跑 build-all）
STAGE_OFF="$OUT_DIR/hdqn-offline-${VERSION}-linux-amd64"
mkdir -p "$STAGE_OFF/web"
cp "$ROOT/backend/target/hdqn-platform.jar" "$STAGE_OFF/hdqn-platform.jar"
cp -r "$ROOT/frontend/dist/"* "$STAGE_OFF/web/"
cp -r "$ROOT/deploy" "$STAGE_OFF/deploy"
rm -f "$STAGE_OFF/deploy/.env" "$STAGE_OFF/deploy/install.conf"
rm -rf "$STAGE_OFF/deploy/backups"
cp "$ROOT/install.sh" "$STAGE_OFF/install.sh"
cp "$ROOT/README.md" "$STAGE_OFF/README.md"
cp -r "$ROOT/docs" "$STAGE_OFF/docs"
sed -i 's/\r$//' "$STAGE_OFF/install.sh" "$STAGE_OFF/deploy/scripts"/*.sh
chmod +x "$STAGE_OFF/install.sh" "$STAGE_OFF/deploy/scripts"/*.sh

if [ "$WITH_JRE" = true ]; then
  mkdir -p "$STAGE_OFF/runtime/jre17"
  JRE_TMP="$(mktemp)"
  curl -fL "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jre/hotspot/normal/eclipse" -o "$JRE_TMP"
  tar -xzf "$JRE_TMP" --strip-components=1 -C "$STAGE_OFF/runtime/jre17"
  rm -f "$JRE_TMP"
fi
if [ "$FULL_OFFLINE" = true ]; then
  mkdir -p "$STAGE_OFF/debs/docker" "$STAGE_OFF/images"
  if command -v apt-get >/dev/null 2>&1; then
    (cd "$STAGE_OFF/debs/docker" && apt-get download docker.io docker-compose-v2 containerd runc 2>/dev/null || apt-get download docker-ce docker-ce-cli containerd.io docker-compose-plugin 2>/dev/null || true)
  fi
  for img in mysql:8.0 eclipse-temurin:17-jre-alpine nginx:1.27-alpine; do
    docker pull "$img"
  done
  docker save -o "$STAGE_OFF/images/hdqn-base-images.tar" mysql:8.0 eclipse-temurin:17-jre-alpine nginx:1.27-alpine
fi

cat > "$STAGE_OFF/offline-manifest.json" <<EOF
{
  "name": "hdqn-platform",
  "version": "${VERSION}",
  "mode": "offline-bundle",
  "withJre": ${WITH_JRE},
  "withDockerImages": ${FULL_OFFLINE},
  "withDockerDebs": ${FULL_OFFLINE}
}
EOF
tar -czf "$OUT_DIR/hdqn-offline-${VERSION}-linux-amd64.tar.gz" -C "$OUT_DIR" "hdqn-offline-${VERSION}-linux-amd64"
rm -rf "$STAGE_OFF"

(cd "$OUT_DIR" && sha256sum hdqn-online-install.sh hdqn-release-linux-amd64.tar.gz "hdqn-offline-${VERSION}-linux-amd64.tar.gz" > SHA256SUMS.txt)
ls -lh "$OUT_DIR"
