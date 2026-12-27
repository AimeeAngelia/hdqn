#!/usr/bin/env bash
set -euo pipefail

# 每日备份 MySQL 8 数据库并保留 14 天
# 定时任务示例：30 2 * * * /opt/hdqn/deploy/scripts/backup-mysql.sh >> /var/log/hdqn-backup.log 2>&1

DEPLOY_DIR="$(cd "$(dirname "$0")/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$DEPLOY_DIR/backups}"
KEEP_DAYS="${KEEP_DAYS:-14}"
STAMP="$(date +%Y%m%d-%H%M%S)"
OUT_FILE="$BACKUP_DIR/hdqn-$STAMP.sql.gz"

mkdir -p "$BACKUP_DIR"

if [ -f "$DEPLOY_DIR/.env" ]; then
  set -a
  # shellcheck disable=SC1091
  source "$DEPLOY_DIR/.env"
  set +a
fi

if docker ps --format '{{.Names}}' | grep -q '^hdqn-mysql$'; then
  docker exec hdqn-mysql mysqldump --no-tablespaces -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" \
    --single-transaction --routines --triggers "${DB_NAME:-hdqn}" | gzip > "$OUT_FILE"
else
  mysqldump --no-tablespaces -h"${DB_HOST:-127.0.0.1}" -P"${DB_PORT:-3306}" -u"${DB_USER:-hdqn}" -p"${DB_PASSWORD}" \
    --single-transaction --routines --triggers "${DB_NAME:-hdqn}" | gzip > "$OUT_FILE"
fi

gzip -t "$OUT_FILE"
test -s "$OUT_FILE"
find "$BACKUP_DIR" -name 'hdqn-*.sql.gz' -mtime +"$KEEP_DAYS" -delete
echo "[$(date '+%F %T')] 备份成功：$OUT_FILE ($(du -h "$OUT_FILE" | cut -f1))"
