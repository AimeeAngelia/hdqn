# 河南大学青年融媒体中心综合管理平台（HDQN Platform）

面向 **Ubuntu 22.04** 生产部署的纯净现代工程：采用 **「公开门户 + 统一登录分流 + 多子系统严格隔离 + 分级系统治理」** 架构，后端根包统一为 **`cn.edu.henu.hdqn`**，全栈纯 **camelCase** 强类型契约与 19 张范式化 **MySQL 8.0** 表结构。

## 核心文档索引

- 📘 **人类阅读版详解**：[docs/PROJECT_GUIDE.md](docs/PROJECT_GUIDE.md)（多系统分流、分级治理、权限矩阵、新子系统接入指南）
- 🤖 **AI / Agent 协作版**：[AGENTS.md](AGENTS.md) & [docs/AI_CONTEXT.md](docs/AI_CONTEXT.md)（架构不变量、表结构、代码地图、校验命令）
- 🏗️ **架构规范速览**：[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- 🚀 **Ubuntu 22.04 极简部署手册**：[docs/DEPLOY_UBUNTU_2204.md](docs/DEPLOY_UBUNTU_2204.md)

## 技术栈总览

| 层级 | 统一技术选型 |
| --- | --- |
| **公开门户 (`/`)** | Vite MPA 独立轻量入口（`frontend/index.html` + `src/portal/`），零 React/AntD/ECharts 污染，字体本地化（`/fonts/`） |
| **统一工作台 (`/app/`)** | React 18 + TypeScript (strict) + Vite 5 MPA + Ant Design 5 + ECharts 5 + xlsx + ESLint 9（统一登录分流 + 系统切换器 + 深色/浅色/跟随系统三态主题 + 路由懒加载 + `RequireSystemAccess` + `ErrorBoundary`） |
| **统一后端 (`/api/v1/**`)** | Spring Boot 3.5.16（Java 17 LTS）模块化单体（`cn.edu.henu.hdqn`）+ Maven Wrapper (`./mvnw`) + `JdbcTemplate` + Flyway + BCrypt |
| **数据库** | MySQL 8.0（InnoDB / `utf8mb4` / `utf8mb4_0900_ai_ci`，19 张表），测试及 `-Pdev` 本地预览使用 H2 MySQL 模式 |
| **认证与权限** | HttpOnly HMAC-SHA256 Cookie（`hdqn_session`）+ 总系统管理员 (`is_super_admin`) + 子系统绑定角色 (`user_system_roles`) + IP 登录限流 + 分级审计日志 (`audit_logs.system_code`) |
| **生产部署** | Ubuntu 22.04 **交互式极简部署向导**（Docker Compose，仅需确认 4 项，内部密钥自动随机生成），附带裸机 **systemd** 备选方案 |

## 快速上线（双安装包 + 交互式向导 + 网页初始化）

### 方式一：在线一键安装（拉取 GitHub Release 预构建包，免编译）

```bash
bash <(curl -fsSL https://gh-proxy.com/https://github.com/AimeeAngelia/hdqn/releases/latest/download/hdqn-online-install.sh)
```

> 备用镜像：`https://ghfast.top/https://github.com/AimeeAngelia/hdqn/releases/latest/download/hdqn-online-install.sh`，海外服务器可直连 `https://github.com/AimeeAngelia/hdqn/releases/latest/download/hdqn-online-install.sh`。

### 方式二：离线完整版安装（内置 Linux x64 便携 JRE 17）

直接从 [GitHub Releases](https://github.com/AimeeAngelia/hdqn/releases) 下载 `hdqn-offline-2.0.0-linux-amd64.tar.gz`（国内加速：`https://gh-proxy.com/https://github.com/AimeeAngelia/hdqn/releases/download/v2.0.0/hdqn-offline-2.0.0-linux-amd64.tar.gz`），上传到目标服务器解压后执行：

```bash
tar -xzf hdqn-offline-2.0.0-linux-amd64.tar.gz
cd hdqn-offline-2.0.0-linux-amd64
bash install.sh
```

> 如需自行本地打包（含全离线 Docker 镜像/`deb`），可在构建机执行 `bash tools/build-offline-bundle.sh --full-offline`（Windows 用 `pwsh tools/build-offline-bundle.ps1 -WithJre`）。

安装向导支持 **安装前环境体检与缺失依赖智能引导、自动创建专用系统用户（默认 `hdqn`）、Docker / systemd 双运行模式、SQLite / 内置 MySQL 8 / 外部 MySQL 8 三数据库模式、JVM 内存自动推荐**；管理员账号密码、站点名称、默认外观与启用的子系统全部在**首次打开 `/app/` 的网页向导**中完成。安装完成后可在终端随时输入 **`hdqn`** 打开交互式运维管理菜单。

详细说明见 [docs/DEPLOY_UBUNTU_2204.md](docs/DEPLOY_UBUNTU_2204.md) 与图文教程 [docs/INSTALL_AND_CLI_GUIDE.md](docs/INSTALL_AND_CLI_GUIDE.md)。

## 分级角色与权限速览

- **总系统管理员（`admin`）**：默认进入「平台总控台」，可切换进入所有子系统，统筹管理全平台人员、全局与子系统字典、全站审计日志，以及 **系统设置与运维**（站点外观/安全策略、子系统启停、数据库测试与一键切换迁移、ZIP 全量备份恢复与服务器迁移）。
- **工作台账（`ledger`）**：
  - `admin`（台账管理员）：全权管理台账数据 + 本系统人员（含添加/移出已有人员）+ 计划分类字典 + 台账审计日志；
  - `member`（台账成员）：可看概览与全部台账、新增/导入记录、仅可改删自己录入的记录，看不到设备与总控系统。
- **设备管家（`equipment`）**：
  - `admin`（设备管理员）：全权管理设备/借还/维修（含删除报修）+ 本系统人员 + 设备字典 + 设备审计日志；
  - `manager`（设备库管）：设备维护、审批借还、完结维修、查看设备审计日志（不可删报修、不可管人员与字典）；
  - `member`（设备成员）：查看设备台账、仅看本人借还与报修、提交借用申请/归还/报修，看不到台账与总控系统。
- **团团周历（`weekly`）**：
  - `admin`（周历管理员）：期次增删、全量活动审核与排序、多条件 Excel 导出、本系统人员 + 部门/学院字典 + 周历审计日志；
  - `editor`（活动审核员）：期次编辑与状态流转、全量活动审核/驳回/导入、多条件 Excel 导出、周历审计日志；
  - `dept_reporter`（校级部门填报员）：默认直达自主申报填报页，锁定校级部门层级，仅查看/改删本人填报（通过后锁定）；
  - `college_reporter`（院级学院填报员）：默认直达自主申报填报页，锁定院级学院层级，仅查看/改删本人填报（通过后锁定）。
