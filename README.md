# 河南大学青年融媒体中心综合管理平台（HDQN Platform）

面向 **Ubuntu 22.04** 生产部署的纯净现代工程：无任何历史包袱与旧版兼容代码，后端根包统一为 **`cn.edu.henu.hdqn`**，全栈统一 **camelCase** 强类型契约与范式化 **MySQL 8.0** 表结构。

## 技术栈总览

| 层级 | 统一技术选型 |
| --- | --- |
| **公开门户 (`/`)** | 原生 HTML / CSS / JS（字体已本地化，`portal/`） |
| **统一工作台 (`/app/`)** | React 18 + TypeScript (strict) + Vite 5 + Ant Design 5 + ECharts 5 + xlsx + ESLint 9 |
| **统一后端 (`/api/v1/**`)** | Spring Boot 3.5.16（Java 17 LTS）模块化单体（`cn.edu.henu.hdqn`）+ `JdbcTemplate` + Flyway + BCrypt |
| **数据库** | MySQL 8.0（InnoDB / `utf8mb4` / `utf8mb4_0900_ai_ci`），测试使用 H2 MySQL 模式 |
| **认证与权限** | HttpOnly HMAC-SHA256 会话 Cookie（`hdqn_session`）+ 三角色 RBAC（`admin` / `manager` / `user`）+ IP 登录限流 + 统一审计日志 |
| **生产部署** | Ubuntu 22.04 **Docker Compose**（MySQL 8 + Backend + Nginx 1.27），附带裸机 **systemd** 备选方案 |

## 目录结构

```text
henu youth/
├── portal/                       # 公开门户首页（挂载于 /）
├── frontend/                     # React 18 + TS + AntD 5 统一工作台（挂载于 /app/）
├── backend/                      # Spring Boot 3.5 + Flyway 后端（cn.edu.henu.hdqn）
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
│   ├── nginx/                    # Docker Nginx 与裸机 Nginx 配置
│   ├── systemd/                  # hdqn-platform.service 与环境变量模板
│   └── scripts/                  # deploy / backup / api-smoke / verify 脚本
├── tools/
│   ├── build-all.sh              # Linux 单 Jar 一体化打包脚本
│   └── build-all.ps1             # Windows 单 Jar 一体化打包脚本
└── docs/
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
