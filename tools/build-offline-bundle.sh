#!/usr/bin/env bash
set -euo pipefail

# 构建 HDQN 离线完整安装包（Linux）
# 用法：
#   bash tools/build-offline-bundle.sh                      # 仅预构建单 JAR + 前端
#   bash tools/build-offline-bundle.sh --with-jre           # 额外内嵌 Linux x64 便携 JRE 17
#   bash tools/build-offline-bundle.sh --with-docker-images # 额外导出 MySQL/JRE/Nginx 镜像
#   bash tools/build-offline-bundle.sh --full-offline       # 全离线：JRE 17 + Docker 镜像 + Docker .deb

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="2.0.0"
WITH_JRE=false
WITH_IMAGES=false
WITH_DOCKER_DEBS=false

for arg in "$@"; do
  case "$arg" in
    --with-jre)           WITH_JRE=true ;;
    --with-docker-images) WITH_IMAGES=true ;;
    --full-offline)       WITH_JRE=true; WITH_IMAGES=true; WITH_DOCKER_DEBS=true ;;
  esac
done

OUT_DIR="$ROOT/dist-release"
STAGE="$OUT_DIR/hdqn-offline-${VERSION}-linux-amd64"
TARBALL="$OUT_DIR/hdqn-offline-${VERSION}-linux-amd64.tar.gz"

rm -rf "$STAGE" "$TARBALL"
mkdir -p "$STAGE/web"

echo "==> [1/5] 构建前端 (Vite MPA) & 后端单 JAR"
bash "$ROOT/tools/build-all.sh"

echo "==> [2/5] 组装离线安装包目录"
cp "$ROOT/backend/target/hdqn-platform.jar" "$STAGE/hdqn-platform.jar"
cp -r "$ROOT/frontend/dist/"* "$STAGE/web/"
cp -r "$ROOT/deploy" "$STAGE/deploy"
rm -f "$STAGE/deploy/.env" "$STAGE/deploy/install.conf"
rm -rf "$STAGE/deploy/backups"
cp "$ROOT/install.sh" "$STAGE/install.sh"
cp "$ROOT/README.md" "$STAGE/README.md"
cp -r "$ROOT/docs" "$STAGE/docs"

sed -i 's/\r$//' "$STAGE/install.sh" "$STAGE/deploy/scripts"/*.sh
chmod +x "$STAGE/install.sh" "$STAGE/deploy/scripts"/*.sh

if [ "$WITH_JRE" = true ]; then
  echo "==> [3/5] 下载 Linux x64 便携版 Temurin JRE 17"
  mkdir -p "$STAGE/runtime"
  JRE_TMP="$(mktemp)"
  curl -fL "https://api.adoptium.net/v3/binary/latest/17/ga/linux/x64/jre/hotspot/normal/eclipse" -o "$JRE_TMP"
  mkdir -p "$STAGE/runtime/jre17"
  tar -xzf "$JRE_TMP" --strip-components=1 -C "$STAGE/runtime/jre17"
  rm -f "$JRE_TMP"
else
  echo "==> [3/5] 跳过便携 JRE 17（可加 --with-jre 内嵌）"
fi

if [ "$WITH_DOCKER_DEBS" = true ]; then
  echo "==> [4/5] 尝试下载当前 Ubuntu/Debian 架构的 Docker 离线 .deb 包"
  mkdir -p "$STAGE/debs/docker"
  if command -v apt-get >/dev/null 2>&1; then
    (cd "$STAGE/debs/docker" && apt-get download docker.io docker-compose-v2 containerd runc 2>/dev/null || apt-get download docker-ce docker-ce-cli containerd.io docker-compose-plugin 2>/dev/null || true)
  fi
fi

if [ "$WITH_IMAGES" = true ]; then
  echo "==> [4/5] 导出离线 Docker 镜像 (mysql:8.0, eclipse-temurin:17-jre-alpine, nginx:1.27-alpine)"
  mkdir -p "$STAGE/images"
  for img in mysql:8.0 eclipse-temurin:17-jre-alpine nginx:1.27-alpine; do
    docker pull "$img"
  done
  docker save -o "$STAGE/images/hdqn-base-images.tar" mysql:8.0 eclipse-temurin:17-jre-alpine nginx:1.27-alpine
fi

cat > "$STAGE/offline-manifest.json" <<EOF
{
  "name": "hdqn-platform",
  "version": "${VERSION}",
  "builtAt": "$(date -Iseconds)",
  "withJre": ${WITH_JRE},
  "withDockerImages": ${WITH_IMAGES},
  "withDockerDebs": ${WITH_DOCKER_DEBS}
}
EOF

echo "==> [5/5] 压缩生成离线安装包"
tar -czf "$TARBALL" -C "$OUT_DIR" "$(basename "$STAGE")"
rm -rf "$STAGE"
echo "✅ 离线安装包已生成：$TARBALL ($(du -h "$TARBALL" | cut -f1))"
