# 河南大学青年融媒体中心 · 综合管理平台（HENU Youth Platform）

面向 **Ubuntu 22.04** 生产部署的深度重构统一平台：将原有的「工作台账（React + Fastify/Spring Boot + MySQL）」「设备管家（Vue 3 + Express/Spring Boot + SQLite）」「河大青年门户首页」合并为**一套统一账号、一套权限体系、一套技术栈、一套部署流程**的规范工程。

## 技术栈总览

| 层级 | 统一技术选型 |
| --- | --- |
| **公开门户 (`/`)** | 原生 HTML / CSS / JS（字体已本地化，`portal/`） |
| **统一工作台 (`/app/`)** | React 18 + TypeScript (strict) + Vite 5 + Ant Design 5 + ECharts 5 + xlsx + ESLint 9 |
| **统一后端 (`/api/v1/**`)** | Spring Boot 3.5.16（Java 17 LTS）模块化单体 + `JdbcTemplate` + Flyway + BCrypt/SCrypt 兼容 |
| **数据库** | MySQL 8.0（InnoDB / `utf8mb4` / `utf8mb4_0900_ai_ci`），测试环境 H2 MySQL 模式 |
| **认证与权限** | 统一 HttpOnly HMAC-SHA256 会话 Cookie + 三角色 RBAC（`admin` / `manager` / `user`）+ IP 限流 + 全量审计日志 |
| **生产部署** | Ubuntu 22.04 **Docker Compose**（MySQL 8 + Backend + Nginx 1.27）为主，附带裸机 **systemd** 备选方案 |

## 目录结构

```text
henu youth/
├── portal/                       # 公开门户首页（挂载于 /）
├── frontend/                     # 统一 React 18 + TS + AntD 5 前端（挂载于 /app/）
├── backend/                      # 统一 Spring Boot 3.5 + Flyway 后端（cn.edu.henu.youth）
│   ├── src/main/java/.../
│   │   ├── common/               # 统一响应、异常、时钟、文本/日期工具
│   │   ├── config/               # 配置、拦截器注册、SPA 回退、首次初始化
│   │   ├── security/             # 密码兼容升级、Cookie 会话、限流、RBAC 拦截器
│   │   ├── system/               # 用户管理、基础字典、统一审计日志
│   │   ├── ledger/               # 工作台账域（推文、计划、活动、统计、meta）
│   │   └── equipment/            # 设备管家域（设备、借还、维修、概览）
│   ├── src/main/resources/db/migration/V1__init_schema.sql
│   └── src/test/                 # JUnit 5 + H2 + MockMvc 集成测试
├── deploy/
│   ├── docker-compose.yml        # Ubuntu 22.04 一键全栈编排
│   ├── .env.example              # 环境变量模板
│   ├── mysql/init.sql            # 库级字符集初始化
│   ├── migrations/legacy-seed.sql# 双旧库全量合并迁移 SQL（已实测生成）
│   ├── nginx/                    # Docker Nginx 与裸机 Nginx 配置
│   ├── systemd/                  # 裸机单 Jar 部署 systemd 单元
│   └── scripts/                  # deploy / backup / api-smoke / verify 脚本
├── tools/
│   ├── migrate-legacy-to-mysql.mjs # 零依赖双 SQLite → MySQL 合并工具
│   ├── build-all.sh              # Linux 一体化打包脚本
│   └── build-all.ps1             # Windows 一体化打包脚本
├── docs/
│   ├── ARCHITECTURE.md           # 架构与接口规范文档
│   └── DEPLOY_UBUNTU_2204.md     # Ubuntu 22.04 上线与运维手册
└── archive/legacy-2026-12/       # 原有旧版目录归档（本地保留，不纳入 Git）
```

## 快速上线（Ubuntu 22.04 Docker Compose）

```bash
cp deploy/.env.example deploy/.env
# 编辑 deploy/.env，修改 DB_PASSWORD / MYSQL_ROOT_PASSWORD / APP_PASSWORD / APP_SECRET
bash deploy/scripts/deploy-ubuntu.sh
```

如需导入旧版历史数据（88 篇推文、10 条计划、21 台设备、11 条借还、6 条维修、84 条审计日志）：

```bash
docker exec -i henu-youth-mysql mysql -uqingmei -p"$DB_PASSWORD" henu_youth < deploy/migrations/legacy-seed.sql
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
