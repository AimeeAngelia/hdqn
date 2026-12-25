# 河南大学青年融媒体中心综合管理平台（HDQN Platform）

面向 **Ubuntu 22.04** 生产部署的纯净现代工程：无任何历史包袱与旧版兼容代码，后端根包统一为 **`cn.edu.henu.hdqn`**，全栈统一 **camelCase** 强类型契约与范式化 **MySQL 8.0** 表结构。

## 核心文档索引

- 📘 **人类阅读版详解**：[docs/PROJECT_GUIDE.md](docs/PROJECT_GUIDE.md)（业务全景、架构图、ER 图、二次开发指南、动态站演进路线）
- 🤖 **AI / Agent 协作版**：[AGENTS.md](AGENTS.md) & [docs/AI_CONTEXT.md](docs/AI_CONTEXT.md)（结构化架构不变量、API/DB 速查、踩坑清单）
- 🏗️ **架构规范速览**：[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- 🚀 **Ubuntu 22.04 部署手册**：[docs/DEPLOY_UBUNTU_2204.md](docs/DEPLOY_UBUNTU_2204.md)

## 技术栈总览

| 层级 | 统一技术选型 |
| --- | --- |
| **公开门户 (`/`)** | Vite MPA 独立轻量入口（`frontend/index.html` + `src/portal/`），零 AntD/ECharts 污染，字体本地化（`/fonts/`） |
| **统一工作台 (`/app/`)** | React 18 + TypeScript (strict) + Vite 5 MPA + Ant Design 5 + ECharts 5 + xlsx + ESLint 9（路由懒加载 + 声明式路由表 + ErrorBoundary + 403 页） |
| **统一后端 (`/api/v1/**`)** | Spring Boot 3.5.16（Java 17 LTS）模块化单体（`cn.edu.henu.hdqn`）+ Maven Wrapper (`./mvnw`) + `JdbcTemplate` + Flyway + BCrypt |
| **数据库** | MySQL 8.0（InnoDB / `utf8mb4` / `utf8mb4_0900_ai_ci`），测试及 `-Pdev` 本地预览使用 H2 MySQL 模式 |
| **认证与权限** | HttpOnly HMAC-SHA256 会话 Cookie（`hdqn_session`）+ 三角色 RBAC（`admin` / `manager` / `user`）+ IP 登录限流 + 统一审计日志 |
| **生产部署** | Ubuntu 22.04 **Docker Compose**（MySQL 8 + Backend + Nginx 1.27，`/assets/` 与 `/fonts/` 30 天 immutable 缓存），附带裸机 **systemd** 备选方案 |

## 目录结构

```text
henu youth/
├── AGENTS.md                     # AI Coding Agent 自动发现入口
├── frontend/                     # Vite MPA 双入口统一前端工程
│   ├── index.html                # 公开门户首页（挂载于 /）
│   ├── app/index.html            # 统一工作台 SPA（挂载于 /app/）
│   ├── public/fonts/             # 本地化字体子集（208 个文件）
│   └── src/
│       ├── portal/               # 门户专属 JS/CSS（零 React/AntD 依赖）
│       ├── router/               # 声明式单一数据源路由表与 RBAC 守卫
│       ├── components/           # ErrorBoundary、ForbiddenPage 与业务弹窗
│       ├── api/                  # 强类型 Fetch 封装
│       ├── pages/                # 懒加载工作台页面
│       └── types/                # 与后端 record DTO 对齐的 TS 类型
├── backend/                      # Spring Boot 3.5 + Flyway 后端（cn.edu.henu.hdqn）
│   ├── mvnw / mvnw.cmd           # 标准 Maven Wrapper（Maven 3.9.9）
│   ├── .mvn/wrapper/
│   ├── src/main/java/cn/edu/henu/hdqn/
│   │   ├── common/               # ApiResponse、PageResponse、异常、时钟、SQL 工具
│   │   ├── config/               # 属性、拦截器、SPA 回退、首次初始化
│   │   ├── security/             # BCrypt、hdqn_session Cookie、限流、RBAC
│   │   ├── system/               # 用户、基础字典、统一审计日志
│   │   ├── ledger/               # 工作台账（推文、计划、活动、统计、meta）
│   │   └── equipment/            # 设备管家（设备、借还、维修、概览）
│   ├── src/main/resources/db/migration/V1__init_schema.sql
│   ├── src/test/java/cn/edu/henu/hdqn/
│   └── Dockerfile
├── deploy/
│   ├── docker-compose.yml        # hdqn-mysql / hdqn-backend / hdqn-nginx
│   ├── .env.example              # 环境变量模板
│   ├── mysql/init.sql            # hdqn 库级字符集初始化
│   ├── nginx/                    # Docker Nginx 与裸机 Nginx 配置（含 /assets/、/fonts/ 强缓存）
│   ├── systemd/                  # hdqn-platform.service 与环境变量模板
│   └── scripts/                  # deploy / backup / api-smoke / verify 脚本
├── tools/
│   ├── build-all.sh              # Linux 单 Jar 一体化打包脚本
│   └── build-all.ps1             # Windows 单 Jar 一体化打包脚本
└── docs/
    ├── PROJECT_GUIDE.md          # 人类阅读版详细讲解文档
    ├── AI_CONTEXT.md             # AI 友好版结构化上下文
    ├── ARCHITECTURE.md           # 架构、范式设计与接口规范
    └── DEPLOY_UBUNTU_2204.md     # Ubuntu 22.04 上线与运维手册
```

## 快速上线（Ubuntu 22.04 Docker Compose）

```bash
cp deploy/.env.example deploy/.env
# 编辑 deploy/.env，修改 DB_PASSWORD / MYSQL_ROOT_PASSWORD / APP_PASSWORD / APP_SECRET
bash deploy/scripts/deploy-ubuntu.sh
```

详细步骤与裸机 `systemd` 方案见 [docs/DEPLOY_UBUNTU_2204.md](docs/DEPLOY_UBUNTU_2204.md)。

## 角色与权限矩阵

| 能力 | `admin`（管理员） | `manager`（设备库管） | `user`（普通用户） |
| --- | --- | --- | --- |
| 工作台账：查看全部 | ✅ | ✅ | ✅ |
| 工作台账：增改删 / 批量删 | 全部记录 | 仅自己录入 | 仅自己录入 |
| 设备管家：设备台账 CRUD / 报废 / 导入 | ✅ | ✅ | ❌（仅查看） |
| 设备管家：借出申请 | 直接生效 | 直接生效 | 待审批 |
| 设备管家：借还审批 / 逾期督办 / 维修处理 | ✅ | ✅ | ❌（仅归还本人） |
| 系统管理：基础字典 / 用户管理 | ✅ | ❌ | ❌ |
| 系统管理：审计日志 | 全部模块 | 仅设备模块 | ❌ |
