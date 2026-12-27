# Ubuntu 22.04 部署与运维手册

## 方案 A：Docker Compose 一键交互式部署（推荐）

### 1. 服务器前置准备（Ubuntu 22.04 LTS）

```bash
sudo apt update && sudo apt install -y ca-certificates curl git openssl
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker "$USER"
# 重新登录后验证
docker --version && docker compose version
```

### 2. 拉取代码并运行交互式部署向导

**无需手动复制或编辑 `.env`**：直接执行部署脚本，内部数据库密码与会话签名密钥会自动强随机生成，你只需按中文提示确认 **4 个问题**（每项都有默认值与解释，一路回车也可完成）：

```bash
sudo mkdir -p /opt/hdqn && sudo chown "$USER:$USER" /opt/hdqn
git clone <你的仓库地址> /opt/hdqn
cd /opt/hdqn
bash deploy/scripts/deploy-ubuntu.sh
```

向导仅询问 4 项：
1. **Web 访问端口（`HTTP_PORT`）**：默认 `80`；若宿主机已有站点占用 80，可改填 `8080` 或 `18080`。
2. **总系统管理员 `admin` 初始口令（`APP_PASSWORD`）**：仅首次空库启动生效；回车自动生成 16 位强随机口令并在结束时打印一次，也可自定义（至少 8 位）。
3. **HTTPS 安全 Cookie 策略（`APP_COOKIE_SECURE`）**：默认 `auto`（HTTP IP 可直接登录，套上 HTTPS 域名/反代后自动启用 `Secure`）。
4. **后端 JVM 内存档位（`JAVA_OPTS`）**：脚本自动读取本机物理内存并推荐对应档位（2GB 轻量 / 4GB 标准 / 8GB+ 充裕）。

> 日常更新代码后再次执行 `bash deploy/scripts/deploy-ubuntu.sh`，默认回车沿用已有 `deploy/.env` 重新构建启动。如需 CI/自动化无交互部署，可传入 `--non-interactive`（支持环境变量覆盖）。

### 3. 登录后初始配置

用总系统管理员 `admin` 登录 `http://<服务器IP>[:端口]/app/`，会自动进入 **平台总控台**：
1. 点击左下角头像 → **修改口令**；
2. 在「全部人员与账号」中创建各子系统的管理员（台账管理员 / 设备管理员 / 设备库管 / 周历管理员 / 审核排版员）与普通成员/填报员；
3. 子系统管理员登录后即可自主管理本系统人员、本系统字典与本系统审计日志。

> **附件持久化说明**：`weekly` 子系统上传的活动海报与报名二维码保存于容器内 `UPLOAD_DIR`（默认 `/app/uploads`），已通过 Docker 命名卷 `uploads_data` 持久化；裸机部署请确保 `hdqn-platform.env` 中配置 `UPLOAD_DIR=/opt/hdqn/uploads` 并赋予运行用户读写权限。

### 4. 一键验收与冒烟测试

```bash
bash deploy/scripts/api-smoke.sh http://127.0.0.1:<端口> admin '<管理员口令>'
```

### 5. 定时备份

```bash
sudo crontab -e
# 每天 02:30 自动备份，保留 14 天
30 2 * * * /opt/hdqn/deploy/scripts/backup-mysql.sh >> /var/log/hdqn-backup.log 2>&1
```

---

## 方案 B：裸机 systemd + Nginx（适合离线内网服务器）

1. 在构建机安装 `JDK 17+`、`Node 20+` 后执行 `bash tools/build-all.sh`（内置 Maven Wrapper，无需预装 Maven），产出单 Jar：`backend/target/hdqn-platform.jar`。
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
