# HDQN 综合管理平台 · 安装与 `hdqn` 运维管理图文指南

本指南基于在纯净环境（`Ubuntu 24.04 LTS` / `3.6 GiB RAM`）上**清空旧数据后的真实从零安装过程**编写，所有终端图与网页图均为实测采集，涵盖 **在线/离线双安装包、缺失依赖智能回退、自动创建专用系统用户 `hdqn`、SQLite 与 MySQL 8 双引擎支持、首次网页初始化向导** 以及 **`hdqn` 命令行全 16 项管理功能**。

---

## 一、在线安装包从哪里拉取？

- **默认安装包来源**：GitHub 公开仓库 [`https://github.com/AimeeAngelia/hdqn`](https://github.com/AimeeAngelia/hdqn) 的 [GitHub Releases](https://github.com/AimeeAngelia/hdqn/releases)（`install.sh` 与 `hdqn update` 均默认拉取预构建包，内置国内下载加速代理 `gh-proxy.com` / `ghfast.top` 自动回退），同时支持通过环境变量自定义来源：
  - `HDQN_GITHUB_REPO`：替换为自定义 GitHub 仓库（默认 `AimeeAngelia/hdqn`）
  - `HDQN_RELEASE_VERSION`：指定发布标签版本（默认 `latest`）
  - `HDQN_RELEASE_TARBALL`：直接下载自定义 `.tar.gz` 发布包（低配服务器免现场 Maven/npm 编译）
  - `HDQN_REPO_URL` / `HDQN_REPO_BRANCH`：源码回退模式使用的 Git 仓库与分支（仅当清空 `HDQN_GITHUB_REPO` 时启用）
- **一键在线安装命令**：
  ```bash
  bash <(curl -fsSL https://gh-proxy.com/https://github.com/AimeeAngelia/hdqn/releases/latest/download/hdqn-online-install.sh)
  ```
- **国内构建加速**：
  - 安装 Docker 时默认调用 `https://get.docker.com | sh -s -- --mirror Aliyun`（失败自动回退官方源）；
  - 若自行源码构建 Docker 镜像，前端依赖走 `https://registry.npmmirror.com`，后端 Maven 依赖走 `https://maven.aliyun.com/repository/public`。

> **Release 发布说明（GitHub Releases）**：
> - 仓库已内置 `.github/workflows/release.yml`：每次推送版本标签（如 `git tag v2.0.0 && git push github v2.0.0`）时，GitHub Actions 会自动在 `ubuntu-22.04` 环境完成测试、打包并上传：
>   - `hdqn-online-install.sh`（在线模式安装脚本，内置 `HDQN_GITHUB_REPO=AimeeAngelia/hdqn` 与国内加速代理回退）
>   - `hdqn-release-linux-amd64.tar.gz`（在线模式对应的预构建运行包，服务器免编译 20 秒装完）
>   - `hdqn-offline-2.0.0-linux-amd64.tar.gz`（离线完整包，**内嵌 Linux x64 便携 Temurin JRE 17**，POSIX 原生打包，配合 `systemd + SQLite` 零依赖即装即用）
>   - `SHA256SUMS.txt`
> - 离线包直下（`v2.0.0`）：[国内加速下载](https://gh-proxy.com/https://github.com/AimeeAngelia/hdqn/releases/download/v2.0.0/hdqn-offline-2.0.0-linux-amd64.tar.gz) · [备用镜像](https://ghfast.top/https://github.com/AimeeAngelia/hdqn/releases/download/v2.0.0/hdqn-offline-2.0.0-linux-amd64.tar.gz) · [GitHub 直连](https://github.com/AimeeAngelia/hdqn/releases/download/v2.0.0/hdqn-offline-2.0.0-linux-amd64.tar.gz)
> - 如需在本地构建全套安装包，可执行 `bash tools/build-release-packages.sh --with-jre` 或 `pwsh tools/build-release-packages.ps1 -WithJre`。

---

## 二、两种安装方式与数据库选型

| 安装场景 | 推荐组合 | 说明 |
| --- | --- | --- |
| **有网服务器 · 多人正式运营** | Docker Compose + 内置 MySQL 8 | 隔离干净、零宿主机污染、支持自动健康检查与重启拉起 |
| **低配 / 轻量主机（≤ 2GB）** | Docker Compose 或 systemd + **SQLite** | 零数据库容器、单文件存储（`hdqn.db`），备份迁移极其轻松 |
| **已有独立 MySQL / 云 RDS** | Docker Compose 或 systemd + 外部 MySQL 8 | 安装时填写主机/端口/库名/账号即可直接复用 |
| **彻底断网内网裸机** | 离线完整包（`--full-offline`） | 内置预构建单 JAR + 前端 + 便携 JRE 17 + Docker 离线 `.deb` + 容器镜像包 |

### 1. 构建离线安装包

- **Linux 构建机**：
  ```bash
  bash tools/build-offline-bundle.sh                      # 仅预构建单 JAR + 前端
  bash tools/build-offline-bundle.sh --with-jre           # 额外内嵌 Linux x64 便携 Temurin JRE 17
  bash tools/build-offline-bundle.sh --with-docker-images # 额外导出 MySQL/JRE/Nginx 镜像
  bash tools/build-offline-bundle.sh --full-offline       # 全离线：JRE 17 + Docker 镜像 + Docker .deb
  ```
- **Windows 构建机**：
  ```powershell
  pwsh tools/build-offline-bundle.ps1 -WithJre
  ```

产出文件：`dist-release/hdqn-offline-2.0.0-linux-amd64.tar.gz`，上传至目标服务器解压后执行 `bash install.sh` 即可自动进入离线模式。

---

## 三、交互式安装流程实拍

### 1. 启动安装器：环境预检与 5 步配置

运行 `bash install.sh` 后，脚本首先执行**宿主机环境体检**（内存、Docker / Compose、系统 Java 17+、本机 MySQL 及离线包内附组件），再依次询问 5 项最小必要配置（**安装阶段无需设置管理员账号和密码**）：

1. **安装与运行方式**（实时标注 `[已就绪]` / `[离线内置]` / `[在线自动安装]` / `[缺少依赖]`）；
2. **创建专用系统用户**（默认 `hdqn`，独立用户组接管 `data/`、`uploads/`、`logs/`、`deploy/backups/` 权限，避免以 `root` 长期运行业务进程）；
3. **Web 访问端口与监听地址**（自动检测端口占用；仅本机反代时选 `127.0.0.1`）；
4. **数据库引擎**（内置 MySQL 8 / SQLite 单文件库 / 外部 MySQL 8）；
5. **JVM 内存档位**（依据物理内存自动推荐轻量/标准/充裕档位）。

![环境预检与运行模式选择](./images/install-guide/01-install-precheck.png)

### 2. 自动创建专用用户 `hdqn` 并完成部署

确认参数后，脚本自动拉取/解压文件、创建 `hdqn` 专用系统用户与用户组、将 `/usr/local/bin/hdqn` 软链到运维脚本、写入 `deploy/install.conf` 与权限 `600` 的 `.env`，拉起服务并等待 `/api/v1/health` 返回 `UP`：

![创建专用用户 hdqn 与部署完成输出](./images/install-guide/02-install-config-user-db.png)

> 如服务器在内网或公网 IP 探测超时，结束文案中会显示本机内网 IP（如 `10.0.0.4`），请替换为你的实际公网 IP 或域名访问。

### 3. 离线安装包遇到缺失环境怎么办？

当离线包被放到**既没装 Docker、又没装 Java 17+** 的纯净裸机上时，安装器**不会直接报错崩溃退出**，而是清晰列出缺失项和离线包内附组件状态，并提供智能切换引导：

- 若另一模式已就绪（或包内自带便携 JRE 17），可**一键切换**继续完成安装；
- 若两者都缺，提示使用 `bash tools/build-offline-bundle.sh --full-offline`（或 `-WithJre`）重新打包补齐。

![离线环境缺失依赖时的智能引导](./images/install-guide/03-offline-fallback.png)

---

## 四、首次进入网页：3 步初始化向导

安装完成后（生产安装器默认设置 `APP_AUTO_CREATE_ADMIN=false`），首次访问 `http://<服务器IP>:<端口>/app/` 会自动进入 **3 步初始化向导**（支持右上角随时切换深浅色主题）：

### 第 1 步：创建总系统管理员账号（下图展示深色模式）

自定义管理员账号、显示姓名及强口令（至少 8 位），不再使用硬编码默认密码。

![首次运行初始化向导第1步](./images/install-guide/06-web-setup-step1.png)

### 第 2 步：站点品牌与默认外观

设置平台名称、简称、副标题、页脚版权以及新访客默认外观（可选 **全浅色模式 / 深色模式 / 跟随系统**）。

![首次运行初始化向导第2步](./images/install-guide/07-web-setup-step2.png)

### 第 3 步：业务模块、默认字典与会话安全（下图展示浅色模式）

勾选需要启用的业务子系统（工作台账 / 设备管家 / 团团周历），选择是否导入预设基础字典（部门、器材分类、36 所学院等）及首期周历期次，并配置登录态保持天数与 Cookie HTTPS 策略。

![首次运行初始化向导第3步](./images/install-guide/08-web-setup-step3.png)

### 完成初始化：进入全浅色模式「平台总控台」

提交后自动签发管理员登录态并直达总控概览。浅色模式下侧边栏、卡片、抽屉、代码块均统一为清爽亮色风格：

![全浅色模式平台总控台](./images/install-guide/09-light-mode-overview.png)

---

## 五、网页端数据库切换与全量备份（总系统管理员）

进入 **「平台总控台 → 系统设置与运维」**（`/app/admin/settings`），无需登录 SSH 即可完成绝大多数运维操作：

### 0. 学期校历与到期提醒（支持每学期自定义 + 提醒开关）

河南大学每年分两个学期，每学期的开学日期与总周数均不同。总系统管理员可在 **「系统设置与运维 → 学期校历与提醒」**（`/app/admin/settings?tab=semester`）配置：
- 学期名称（内置秋季 / 春季 18 周快速预设）、第一周开学日期、本学期总周数（1~30 周）、到期前提前提醒天数；
- **到期 / 过期提醒开关**：到期前或学期结束后，总控台顶部自动弹出提醒横幅（含「去设置新学期」与「关闭提醒」按钮），关闭后可随时在设置页重新开启；
- 保存后，**「团团周历 → 新建期次」** 会自动依据当前校历推荐周次（如 `第2周`）与起止日期范围。

### 1. MySQL 8 与 SQLite 双向切换与迁移

可实时查看数据库引擎、版本、库大小、连接池和全部 20 张表行数；支持在 **MySQL 8** 与 **SQLite 单文件本地库** 间测试连接、一键 Flyway 建表并迁移全部数据、写入 `db-override.properties` 后优雅重启生效（也支持一键恢复默认环境变量连接）。

![系统设置与运维 - 数据库管理与 SQLite 切换界面](./images/install-guide/10-admin-settings-db-sqlite.png)

### 2. 全量 `.zip` 备份与一键恢复

点击 **「立即创建备份」** 会通过纯 Java 导出含 `database.json` + `database.sql` + `manifest.json`（含 SHA-256 校验）+ 可选 `uploads/` 附件的 `.zip` 备份包。支持下载、删除、一键恢复以及上传外部 `.zip` 迁移包恢复（**每次恢复前均自动生成 `auto-before-restore` 安全回滚快照**）。

![系统设置与运维 - 数据备份与恢复实测截图](./images/install-guide/11-admin-settings-backup.png)

---

## 六、`hdqn` 命令行运维管理控制台

在服务器任意路径输入 **`hdqn`** 即可打开交互式运维菜单（同时支持直接传子命令非交互调用）：

![hdqn 交互式运维管理菜单](./images/install-guide/04-hdqn-cli-menu.png)

### 常用子命令实测输出（`status` / `backup` / `doctor`）

![hdqn status backup doctor 实测输出](./images/install-guide/05-hdqn-status-doctor-backup.png)

### 全部 16 项功能速查表

| 编号 / 子命令 | 功能说明 |
| --- | --- |
| `1` / `hdqn start` | 启动服务（自动识别 Docker / systemd 及 SQLite / MySQL 覆盖文件） |
| `2` / `hdqn stop` | 停止服务 |
| `3` / `hdqn restart` | 重启后端与前端网关 |
| `4` / `hdqn status` | 查看运行模式、数据库类型、专用用户、容器/服务状态与健康检查 |
| `5` / `hdqn logs` | 实时查看最近 120 行日志 |
| `6` / `hdqn config` | 交互修改 Web 端口、监听地址、Cookie 策略与 JVM 内存并自动生效 |
| `7` / `hdqn update` | **更新前自动备份** → 从 GitHub Release 拉取预构建包 → 平滑升级重启（免编译） |
| `8` / `hdqn update-offline` | 从新的离线 `.tar.gz` 安装包平滑升级（自动加载新镜像包） |
| `9` / `hdqn backup` | 导出 MySQL SQL（或 SQLite 单文件）+ 上传附件 + 数据目录压缩包 |
| `10` / `hdqn restore` | 选择历史备份包一键还原并重启 |
| `11` / `hdqn migrate-db` | 交互切换至外部 MySQL 8 或 SQLite 单文件库 |
| `12` / `hdqn migrate-server` | 打包整机迁移包（数据库 + 附件 + 配置），可选直接 SCP 发送至新服务器 |
| `13` / `hdqn import-server <包>` | 在新服务器上导入整机迁移包并重启恢复 |
| `14` / `hdqn reset-admin` | 清除网页端 `db-override.properties` 恢复默认库，或紧急重置管理员口令（兼容 MySQL / SQLite） |
| `15` / `hdqn cron-backup` / `doctor` | 启停每日 `02:30` 自动备份定时任务，或检查用户/内存/磁盘/端口/健康状态 |
| `16` / `hdqn uninstall` | 卸载服务与 `hdqn` 命令（可选保留数据库卷与历史备份） |
