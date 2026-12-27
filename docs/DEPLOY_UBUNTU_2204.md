# Ubuntu 22.04 部署与运维手册（双安装包 + `hdqn` 运维管理菜单）

平台提供极简的交互式安装与运维体验，支持 **在线一键安装包** 与 **离线完整安装包**，均可选 **Docker Compose** 或 **systemd 裸机单 JAR** 运行方式，支持 **SQLite / 内置 MySQL 8 / 外部 MySQL 8** 三种数据库模式，并在安装时自动创建专用系统运行用户（默认 `hdqn`）。

> 含实拍截图的完整流程与命令说明请见：[docs/INSTALL_AND_CLI_GUIDE.md](./INSTALL_AND_CLI_GUIDE.md)。

---

## 一、在线一键安装（推荐，拉取 GitHub Release 预构建包）

```bash
bash <(curl -fsSL https://gh-proxy.com/https://github.com/AimeeAngelia/hdqn/releases/latest/download/hdqn-online-install.sh)
```

> 备用镜像：`https://ghfast.top/https://github.com/AimeeAngelia/hdqn/releases/latest/download/hdqn-online-install.sh`；海外环境可直连 `https://github.com/AimeeAngelia/hdqn/releases/latest/download/hdqn-online-install.sh`。

脚本会自动完成以下步骤：
1. 选择运行方式：`1) Docker Compose（推荐）` 或 `2) systemd 裸机服务`；
2. 配置必要参数：**Web 端口**（自动检测端口冲突）、**监听地址**（`0.0.0.0` 或 `127.0.0.1`）、**数据库模式**（内置 MySQL 8 或连接外部已有 MySQL）、**JVM 内存档位**（按物理内存自动推荐）；
3. 自动生成强随机内部密钥与数据库密码（`chmod 600`），写入 `APP_AUTO_CREATE_ADMIN=false`；
4. 安装全局便利管理命令 **`/usr/local/bin/hdqn`**；
5. 等待 `/api/v1/health` 返回 `UP` 并打印访问地址。

> **零配置账号密码**：管理员账号、口令、平台名称、默认外观（全浅色 / 深色 / 跟随系统）、启用模块、是否导入默认字典等，全部在**安装完成后首次打开 `http://<服务器IP>:<端口>/app/` 时通过网页向导设置**！

---

## 二、离线完整安装包（适合内网或受限网络）

### 1. 直接下载官方 Release 离线包（推荐）

前往 [GitHub Releases v2.0.0](https://github.com/AimeeAngelia/hdqn/releases/tag/v2.0.0) 下载 `hdqn-offline-2.0.0-linux-amd64.tar.gz`（内置 Linux x64 便携 Temurin JRE 17）：
- 国内加速：`https://gh-proxy.com/https://github.com/AimeeAngelia/hdqn/releases/download/v2.0.0/hdqn-offline-2.0.0-linux-amd64.tar.gz`
- 备用镜像：`https://ghfast.top/https://github.com/AimeeAngelia/hdqn/releases/download/v2.0.0/hdqn-offline-2.0.0-linux-amd64.tar.gz`
- 直连下载：`https://github.com/AimeeAngelia/hdqn/releases/download/v2.0.0/hdqn-offline-2.0.0-linux-amd64.tar.gz`

### 2. 或在构建机自行生成全离线包

- Linux / macOS（支持加 `--with-docker-images` 一并导出 `mysql:8.0`、`eclipse-temurin:17-jre-alpine`、`nginx:1.27-alpine` 实现 100% 断网 Docker 部署）：
  ```bash
  bash tools/build-offline-bundle.sh
  # 或包含 Docker 基础镜像：
  bash tools/build-offline-bundle.sh --with-docker-images
  ```
- Windows PowerShell：
  ```powershell
  pwsh tools/build-offline-bundle.ps1
  ```

产出文件：`dist-release/hdqn-offline-2.0.0-linux-amd64.tar.gz`。

### 2. 在目标服务器离线安装

```bash
tar -xzf hdqn-offline-2.0.0-linux-amd64.tar.gz
cd hdqn-offline-2.0.0-linux-amd64
bash install.sh
```

安装器会自动识别 `offline-manifest.json`，零 Maven / npm 联网直接加载预构建单 JAR 与静态资源。

---

## 三、`hdqn` 运维管理菜单

在服务器终端直接输入 **`hdqn`** 即可打开交互式管理菜单：

| 选项 / 子命令 | 功能 |
| --- | --- |
| `hdqn start / stop / restart` | 启动 / 停止 / 重启平台服务 |
| `hdqn status` | 查看运行模式、容器/服务状态与健康检查 |
| `hdqn logs` | 查看实时运行日志 |
| `hdqn config` | 修改端口、监听地址、Cookie 策略、JVM 内存并生效 |
| `hdqn update` | 自动备份后从 GitHub Release 拉取预构建包平滑升级（免编译） |
| `hdqn update-offline` | 从新的离线 `.tar.gz` 安装包升级 |
| `hdqn backup` | 导出数据库 SQL + 上传附件 + 数据目录为压缩包 |
| `hdqn restore` | 从历史备份包一键恢复 |
| `hdqn migrate-db` | 测试目标 MySQL 8、迁移全部数据并切换连接 |
| `hdqn migrate-server` | 整机打包（可选直接 SCP 发送到目标服务器） |
| `hdqn import-server <包>` | 在新服务器上导入整机迁移包 |
| `hdqn reset-admin` | 恢复默认数据库连接或紧急重置管理员口令 |
| `hdqn cron-backup / doctor` | 管理每日 02:30 自动备份定时任务 / 环境端口自检 |
| `hdqn uninstall` | 卸载平台（可选保留数据卷与备份） |

---

## 四、网页端运维（总系统管理员）

登录后进入 **「平台总控台 → 系统设置与运维」**（`/app/admin/settings`），无需登录 SSH 即可完成：
- **站点与安全设置**：名称、简称、副标题、页脚、新访客默认主题、登录态天数、Cookie 安全策略、子系统启停开关；
- **数据库管理与切换**：查看当前数据库引擎/版本/连接池/各表行数，在线测试目标 MySQL 8 连接，一键迁移全部 20 张表并写入 `db-override.properties`，支持优雅重启生效与恢复默认；
- **数据备份与恢复**：创建含 `database.json` + `database.sql` + 可选上传附件的 `.zip` 全量备份包（含 SHA-256 校验），支持下载、删除、一键恢复（**恢复前自动生成回滚快照 `auto-before-restore`**）以及上传外部 `.zip` 迁移包还原；
- **服务器迁移与 CLI 指南**：一键生成并下载整机迁移包，内置常用 `hdqn` 命令速查与复制。

---

## 五、旧脚本兼容与 HTTPS 建议

- 原有 `bash deploy/scripts/deploy-ubuntu.sh` 保留兼容（适合已有自动化调用）。
- 面向公网访问时推荐在宿主机 Nginx 或 Cloudflare Tunnel 终结 TLS 并透传 `X-Forwarded-Proto: https`；平台默认 `APP_COOKIE_SECURE=auto` 会自动为 HTTPS 下发 `Secure` Cookie。
