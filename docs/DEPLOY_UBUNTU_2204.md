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
sudo mkdir -p /opt/hdqn && sudo chown "$USER:$USER" /opt/hdqn
git clone <你的仓库地址> /opt/hdqn
cd /opt/hdqn

cp deploy/.env.example deploy/.env
nano deploy/.env
```

务必修改：`DB_PASSWORD`、`MYSQL_ROOT_PASSWORD`、`APP_PASSWORD`、`APP_SECRET`（可用 `openssl rand -base64 32` 生成）。

### 3. 启动全栈服务

```bash
bash deploy/scripts/deploy-ubuntu.sh
```

首次启动 Flyway 会自动创建范式化表结构，同时初始化默认部门/分类/存放位置与管理员账号 `admin`（口令来自 `APP_PASSWORD`）。登录后请立即修改管理员口令。

### 4. 一键验收与冒烟测试

```bash
bash deploy/scripts/verify-ubuntu.sh
# 或仅跑接口冒烟
bash deploy/scripts/api-smoke.sh http://127.0.0.1 admin '你的管理员密码'
```

### 5. 定时备份

```bash
sudo crontab -e
# 每天 02:30 自动备份，保留 14 天
30 2 * * * /opt/hdqn/deploy/scripts/backup-mysql.sh >> /var/log/hdqn-backup.log 2>&1
```

---

## 方案 B：裸机 systemd + Nginx（适合离线内网服务器）

1. 在构建机安装 `JDK 17+`、`Maven`、`Node 22` 后执行 `bash tools/build-all.sh`，产出单 Jar：`backend/target/hdqn-platform.jar`。
2. 在生产机创建数据库（执行 `deploy/mysql/init.sql`）并授权给 `hdqn` 用户。
3. 部署 Jar 与环境变量：
   ```bash
   sudo useradd -r -s /usr/sbin/nologin hdqn || true
   sudo mkdir -p /opt/hdqn/logs
   sudo cp backend/target/hdqn-platform.jar /opt/hdqn/
   sudo cp deploy/systemd/hdqn-platform.env.example /opt/hdqn/hdqn-platform.env
   sudo chmod 600 /opt/hdqn/hdqn-platform.env
   sudo chown -R hdqn:hdqn /opt/hdqn
   sudo cp deploy/systemd/hdqn-platform.service /etc/systemd/system/
   sudo systemctl daemon-reload && sudo systemctl enable --now hdqn-platform
   ```
4. 配置 Nginx：将 `deploy/nginx/ubuntu-host.conf` 复制到 `/etc/nginx/sites-available/hdqn-platform`，软链至 `sites-enabled/` 后 `sudo nginx -t && sudo systemctl reload nginx`。

## HTTPS 推荐配置

若面向公网或校内统一网关访问，推荐在宿主机 Nginx 或 Cloudflare Tunnel 上终结 TLS 并透传 `X-Forwarded-Proto: https`。后端 `APP_COOKIE_SECURE=auto` 会自动为 HTTPS 请求下发 `Secure` 属性的 HttpOnly Cookie（`hdqn_session`）。
