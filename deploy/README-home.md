# 家裡伺服器部署（測試／備援）

流程：push 到 `dev` → GitHub Actions 打包映像推到 GHCR → 家裡的 self-hosted runner（標籤 `home-server`）拉映像並 `docker compose up -d` → 主機 nginx 反向代理 `127.0.0.1:8080` → HTTPS。
與 EC2 的 `deploy.yml`、`staff-app.yml` 互不影響。

容器：`frontend`（Nginx＋Vue，綁 `127.0.0.1:8080`，再轉發 `/api/` 給 app、`/files/` 給 MinIO）、`app`（Spring Boot，容器內 8081，另綁 `127.0.0.1:8081` 供除錯）、`mysql`、`redis`、`minio`。
MySQL、Redis、MinIO 不發布任何埠。映像：`ghcr.io/center783-tech/carwash-system`（後端）、`ghcr.io/center783-tech/carwash-system-web`（前端），各有 `latest` 與 commit SHA 標籤。

## 伺服器端要手動做的事（只做一次）

1. **安裝 Docker**：`sudo apt install -y docker.io docker-compose-v2`，`sudo usermod -aG docker center783`，重新登入後 `docker compose version` 確認。
2. **建立 `~/carwash/.env`**：依 `deploy/.env.example` 填值，`chmod 600 ~/carwash/.env`。強密碼用 `openssl rand -hex 24`。此檔只存在伺服器，不進 Git。
3. **安裝 self-hosted runner**：repo → Settings → Actions → Runners → New self-hosted runner（Linux／x64），labels 填 `home-server`，`sudo ./svc.sh install center783 && sudo ./svc.sh start`。repo 必須維持 Private。
4. **建立 GitHub Environment**：Settings → Environments → New environment，名稱 `home-test`（可限制只允許 `dev` 分支）。
5. **網域與 nginx**：DuckDNS 建子網域；主機 nginx 站台 `proxy_pass http://127.0.0.1:8080;`，並加 `X-Forwarded-For`、`X-Forwarded-Proto`、`Host` 標頭（`client_max_body_size 6m`；SSE 路徑 `/api/staff/events` 建議另加 `proxy_buffering off; proxy_read_timeout 1h;`）；`sudo certbot --nginx -d <網域>`。
6. 若 `~/carwash/.env` 不在 `/home/center783/carwash/.env`，部署指令前設 `CARWASH_ENV_FILE=<路徑>`。

## 平板 App 更新檔（只做一次）

平板 App 預設連 `https://carwash-home.duckdns.org/api`，更新檔網址是 `/carwash/staff-app/latest.json`。
push 到 `dev` 且改到 `staff_app/` 時，`staff-app.yml` 的 `publish-home` 會把 APK 與 `latest.json` 放進伺服器的 `~/carwash/staff-app/`。
主機 nginx 要多加一段，**放在 `location /` 之前**（較具體的路徑會優先）：

```
location /carwash/staff-app/ {
    alias /home/center783/carwash/staff-app/;
    default_type application/octet-stream;
}
```

`sudo nginx -t && sudo systemctl reload nginx` 後驗證：`curl -s https://carwash-home.duckdns.org/carwash/staff-app/latest.json` 要看到 JSON（不是網站首頁 HTML）。
nginx 的 `www-data` 要讀得到該資料夾：Ubuntu 的家目錄預設可能是 750，必要時 `chmod o+x /home/center783`。

## 第一次部署

push 到 `dev`（或 Actions 頁面手動執行 `Deploy carwash-system to home server (test)`）。第一次 MySQL 初始化與 Flyway 建表較久，健康檢查最多等 5 分鐘。

驗證（在伺服器上）：

```
docker ps                                   # 看到 5 個容器
curl -I http://127.0.0.1:8080/carwash/      # 前端
curl -s http://127.0.0.1:8081/actuator/health
sudo ss -tlnp | grep -E '3306|6379|9000'    # 應該沒有輸出
```

## 回滾

在 runner 的工作目錄（有 `deploy/` 的 checkout）執行，`<舊的 commit SHA>` 換成要回到的版本：

```
export CARWASH_ENV_FILE=$HOME/carwash/.env
IMAGE_TAG=<舊的 commit SHA> docker compose -f deploy/docker-compose.home.yml --env-file "$CARWASH_ENV_FILE" up -d app frontend
```

注意：資料庫結構（Flyway）不會自動回退，若新版有改資料表，要先還原備份。

## 備份

```
docker exec carwash-home-mysql-1 sh -c 'mysqldump -u root -p"$MYSQL_ROOT_PASSWORD" carwash_db' > ~/carwash/backup-$(date +%F).sql
```

圖片在 volume `carwash-home_minio-data`，需要時另外備份。

## 常見問題

| 狀況 | 檢查 |
|---|---|
| deploy 一直 Queued | runner 沒在線：`sudo ./svc.sh status`；標籤是否 `home-server` |
| 拉映像 unauthorized | workflow 是否登入 ghcr.io；deploy job 有 `packages: read` |
| app 起不來 | `docker logs carwash-home-app-1`；確認 `.env` 有 `JWT_SECRET`、`TOTP_ENC_KEY` |
| 記憶體不足 | `free -h`；調低 `JAVA_OPTS` 的 `-Xmx` 與 compose 的 `mem_limit` |
| HTTPS 後導向變 http | 主機 nginx 要帶 `X-Forwarded-Proto`（app 已設 `FORWARD_HEADERS_STRATEGY=framework`） |
