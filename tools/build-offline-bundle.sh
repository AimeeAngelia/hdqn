#!/usr/bin/env bash
set -euo pipefail

# 构建 HDQN 离线完整安装包（Linux/macOS）
# 用法：
#   bash tools/build-offline-bundle.sh
#   bash tools/build-offline-bundle.sh --with-docker-images

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="2.0.0"
WITH_IMAGES=false

for arg in "$@"; do
  [ "$arg" = "--with-docker-images" ] && WITH_IMAGES=true
done

OUT_DIR="$ROOT/dist-release"
STAGE="$OUT_DIR/hdqn-offline-${VERSION}-linux-amd64"
TARBALL="$OUT_DIR/hdqn-offline-${VERSION}-linux-amd64.tar.gz"

rm -rf "$STAGE" "$TARBALL"
mkdir -p "$STAGE/web"

echo "==> [1/4] 构建前端 (Vite MPA) & 后端单 JAR"
bash "$ROOT/tools/build-all.sh"

echo "==> [2/4] 组装离线安装包目录"
cp "$ROOT/backend/target/hdqn-platform.jar" "$STAGE/hdqn-platform.jar"
cp -r "$ROOT/frontend/dist/"* "$STAGE/web/"
cp -r "$ROOT/deploy" "$STAGE/deploy"
cp "$ROOT/install.sh" "$STAGE/install.sh"
cp "$ROOT/README.md" "$STAGE/README.md"
cp -r "$ROOT/docs" "$STAGE/docs"

sed -i 's/\r$//' "$STAGE/install.sh" "$STAGE/deploy/scripts"/*.sh
chmod +x "$STAGE/install.sh" "$STAGE/deploy/scripts"/*.sh

cat > "$STAGE/offline-manifest.json" <<EOF
{
  "name": "hdqn-platform",
  "version": "${VERSION}",
  "builtAt": "$(date -Iseconds)",
  "withDockerImages": ${WITH_IMAGES}
}
EOF

if [ "$WITH_IMAGES" = true ]; then
  echo "==> [3/4] 导出离线 Docker 镜像 (mysql:8.0, temurin:17-jre-alpine, nginx:1.27-alpine)"
  mkdir -p "$STAGE/images"
  for img in mysql:8.0 eclipse-temurin:17-jre-alpine nginx:1.27-alpine; do
    docker pull "$img"
  done
  docker save -o "$STAGE/images/hdqn-base-images.tar" mysql:8.0 eclipse-temurin:17-jre-alpine nginx:1.27-alpine
else
  echo "==> [3/4] 跳过 Docker 镜像导出（可加 --with-docker-images 打包完全断网镜像）"
fi

echo "==> [4/4] 压缩生成离线安装包"
tar -czf "$TARBALL" -C "$OUT_DIR" "$(basename "$STAGE")"
rm -rf "$STAGE"
echo "✅ 离线安装包已生成：$TARBALL ($(du -h "$TARBALL" | cut -f1))"
