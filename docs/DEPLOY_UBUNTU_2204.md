# Ubuntu 22.04 部署与运维手册

## 方案 A：Docker Compose 一键部署（推荐）

### 1. 服务器前置准备（Ubuntu 22.04 LTS）

```bash
sudo apt update && sudo apt install -y ca-certificates curl git openssl
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker "$USER"
# 重新登录后验证
docker --version && docker compose version
```

### 2. 上传代码与配置环境变量

```bash
sudo mkdir -p /opt/henu-youth && sudo chown "$USER:$USER" /opt/henu-youth
git clone <你的仓库地址> /opt/henu-youth
cd /opt/henu-youth

cp deploy/.env.example deploy/.env
nano deploy/.env
```

务必修改：`DB_PASSWORD`、`MYSQL_ROOT_PASSWORD`、`APP_PASSWORD`、`APP_SECRET`（可用 `openssl rand -base64 32` 生成）。

### 3. 启动全栈服务

```bash
bash deploy/scripts/deploy-ubuntu.sh
```

### 4. 导入旧版历史数据（可选，仅首次空库）

若需要把原工作台账与原设备管家的历史数据合并导入：

```bash
source deploy/.env
docker exec -i henu-youth-mysql mysql -u"$DB_USER" -p"$DB_PASSWORD" "$DB_NAME" < deploy/migrations/legacy-seed.sql
```

> 说明：如导入了旧数据，请将 `deploy/.env` 中的 `APP_SEED_DICTS` 改为 `false`，避免空库启动重复写入默认字典；旧 `admin` 账号（原 Node `scrypt` 哈希）首次登录成功后会自动无感升级为 `BCrypt`。

### 5. 一键验收与冒烟测试

```bash
bash deploy/scripts/verify-ubuntu.sh
# 或仅跑接口冒烟
bash deploy/scripts/api-smoke.sh http://127.0.0.1 admin '你的管理员密码'
```

### 6. 定时备份

```bash
sudo crontab -e
# 每天 02:30 自动备份，保留 14 天
30 2 * * * /opt/henu-youth/deploy/scripts/backup-mysql.sh >> /var/log/henu-youth-backup.log 2>&1
```

---

## 方案 B：裸机 systemd + Nginx（适合离线内网服务器）

1. 安装依赖：`JDK 17+`、`MySQL 8.0`、`Nginx`、`Node 22`（仅打包机器需要 Node/Maven）。
2. 在构建机执行 `bash tools/build-all.sh`，得到包含门户与前端 SPA 的单 Jar：`backend/target/henu-youth-platform.jar`。
3. 建库建号（执行 `deploy/mysql/init.sql` 并授权给 `qingmei`）。
4. 部署 Jar 与环境变量：
   ```bash
   sudo useradd -r -s /usr/sbin/nologin qingmei || true
   sudo mkdir -p /opt/henu-youth/logs
   sudo cp backend/target/henu-youth-platform.jar /opt/henu-youth/
   sudo cp deploy/systemd/henu-youth.env.example /opt/henu-youth/henu-youth.env
   sudo chmod 600 /opt/henu-youth/henu-youth.env
   sudo chown -R qingmei:qingmei /opt/henu-youth
   sudo cp deploy/systemd/henu-youth.service /etc/systemd/system/
   sudo systemctl daemon-reload && sudo systemctl enable --now henu-youth
   ```
5. 配置 Nginx：将 `deploy/nginx/ubuntu-host.conf` 复制到 `/etc/nginx/sites-available/henu-youth`，软链至 `sites-enabled/` 后 `sudo nginx -t && sudo systemctl reload nginx`。

## HTTPS 推荐配置

若面向公网或校内统一网关访问，推荐在宿主机 Nginx 或 Cloudflare Tunnel 上终结 TLS 并透传 `X-Forwarded-Proto: https`。后端 `APP_COOKIE_SECURE=auto` 会自动为 HTTPS 请求下发 `Secure` 属性的 HttpOnly Cookie。
