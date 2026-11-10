#!/usr/bin/env bash
# =========================================================
# carwash_db 每日備份
#   - mysqldump（--single-transaction，不鎖表，營業中也可以跑）→ gzip
#   - 保留最近 KEEP_DAYS 天的備份，舊的自動刪除
#   - 有設定 BACKUP_S3_URI 時，另外上傳一份到 S3（主機壞掉也救得回來）
#
# 用法：
#   1. 複製 scripts/backup.env.example 成 /home/ubuntu/carwash/backup.env，填入帳密（chmod 600）
#   2. 手動測一次：bash /home/ubuntu/carwash/scripts/backup-mysql.sh
#   3. 加到 crontab（每天凌晨 3:17）：
#        17 3 * * * /home/ubuntu/carwash/scripts/backup-mysql.sh >> /home/ubuntu/carwash/backups/backup.log 2>&1
#
# 還原：
#   gunzip -c carwash_db-20261110-031700.sql.gz | mysql -h 127.0.0.1 -u root -p carwash_db
#   （MySQL 在 Docker 裡：gunzip -c 檔名 | docker exec -i <容器名稱> mysql -uroot -p<密碼> carwash_db）
# =========================================================
set -euo pipefail

ENV_FILE="${BACKUP_ENV_FILE:-/home/ubuntu/carwash/backup.env}"
if [ -f "$ENV_FILE" ]; then
  # shellcheck disable=SC1090
  set -a; . "$ENV_FILE"; set +a
fi

DB_NAME="${DB_NAME:-carwash_db}"
DB_HOST="${DB_HOST:-127.0.0.1}"
DB_PORT="${DB_PORT:-3306}"
DB_USER="${DB_USER:-carwash}"
: "${DB_PASSWORD:?請在 $ENV_FILE 設定 DB_PASSWORD}"
BACKUP_DIR="${BACKUP_DIR:-/home/ubuntu/carwash/backups}"
KEEP_DAYS="${KEEP_DAYS:-14}"
# MySQL 跑在 Docker 時填容器名稱（docker ps 看得到），會改用 docker exec 執行 mysqldump
MYSQL_CONTAINER="${MYSQL_CONTAINER:-}"
# 例如 s3://my-bucket/carwash-backups（需先 aws configure 或給 EC2 IAM Role 寫入權限）
BACKUP_S3_URI="${BACKUP_S3_URI:-}"

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
STAMP="$(date +%Y%m%d-%H%M%S)"
FILE="$BACKUP_DIR/${DB_NAME}-${STAMP}.sql.gz"
TMP="$FILE.partial"

DUMP_OPTS=(--single-transaction --quick --triggers --set-gtid-purged=OFF
           --default-character-set=utf8mb4 --no-tablespaces "$DB_NAME")

echo "[$(date '+%F %T')] 開始備份 $DB_NAME"
if [ -n "$MYSQL_CONTAINER" ]; then
  docker exec -e MYSQL_PWD="$DB_PASSWORD" "$MYSQL_CONTAINER" \
    mysqldump -u"$DB_USER" "${DUMP_OPTS[@]}" | gzip -9 > "$TMP"
else
  MYSQL_PWD="$DB_PASSWORD" mysqldump -h "$DB_HOST" -P "$DB_PORT" -u"$DB_USER" "${DUMP_OPTS[@]}" | gzip -9 > "$TMP"
fi

# 確認備份檔不是空的、而且 gzip 完整，才換成正式檔名
gzip -t "$TMP"
if [ "$( (gunzip -c "$TMP" | head -c 1000 | wc -c) 2>/dev/null || true)" -lt 100 ]; then
  echo "備份內容異常（太小），保留 $TMP 供檢查" >&2
  exit 1
fi
mv "$TMP" "$FILE"
chmod 600 "$FILE"
echo "[$(date '+%F %T')] 完成：$FILE ($(du -h "$FILE" | cut -f1))"

if [ -n "$BACKUP_S3_URI" ]; then
  aws s3 cp "$FILE" "${BACKUP_S3_URI%/}/$(basename "$FILE")" --only-show-errors
  echo "[$(date '+%F %T')] 已上傳到 $BACKUP_S3_URI"
fi

# 刪掉超過保留天數的本機備份
find "$BACKUP_DIR" -name "${DB_NAME}-*.sql.gz" -type f -mtime +"$KEEP_DAYS" -print -delete
