# HDQN 综合管理平台 · 详细讲解文档（人类阅读版）

欢迎来到 **河南大学青年融媒体中心综合管理平台（HDQN Platform）**。这份文档专为项目成员、接手维护的同学、后端/前端开发者以及运维人员编写，帮助你从零快速理解整个系统的设计理念、业务全貌、代码组织和二次开发方法。

> 如果你是用 AI 编程助手协作开发，请让它先读取根目录的 [AGENTS.md](../AGENTS.md) 和机器友好版上下文文档 [docs/AI_CONTEXT.md](./AI_CONTEXT.md)。

---

## 1. 这个项目是什么？

HDQN Platform 是服务于**河南大学青年融媒体中心**（运营、综合、内容、视频、视觉五个中心）的一体化数字化平台，由两大部分组成：

1. **公开门户首页（`/`）**：面向全校师生与招新访客的品牌展示站，呈现中心定位、五大中心矩阵、八步内容生产流程、值班节奏与招新信息；右上角提供直达「工作平台」的入口。
2. **内部统一工作平台（`/app/`）**：面向中心成员、设备库管和管理员的后台管理系统，分为三大业务域：
   - **工作台账（Ledger）**：推文台账、工作计划、大型活动排班、统计看板及 Excel 批量导入/导出。
   - **设备管家（Equipment）**：器材台账、借出申请与审批、归还登记、逾期督办、故障报修与设备概览。
   - **系统管理（System）**：用户账号与角色、基础字典（中心/设备分类/存放位置）、全模块审计日志。

---

## 2. 整体系统架构

项目采用**前后端同源、后端模块化单体、Nginx 动静分离**的现代架构，专为 **Ubuntu 22.04 LTS** 生产环境设计。

```mermaid
flowchart LR
  User["浏览器用户<br/>(师生 / 成员 / 库管 / 管理员)"] --> Nginx["Nginx 1.27<br/>(80 / 443)"]

  subgraph Static["Vite MPA 构建产物 (frontend/dist)"]
    Portal["公开门户 /<br/>(index.html + portal.js + portal.css)"]
    Admin["工作平台 /app/<br/>(app/index.html + 懒加载 Chunk)"]
    Assets["/assets/ 与 /fonts/<br/>(30 天 immutable 强缓存)"]
  end

  subgraph Backend["Spring Boot 3.5 (cn.edu.henu.hdqn)"]
    Sec["security<br/>BCrypt + hdqn_session + RBAC + 限流"]
    Sys["system<br/>用户 / 字典 / 审计日志"]
    Led["ledger<br/>推文 / 计划 / 活动 / 统计"]
    Eqp["equipment<br/>设备 / 借还 / 报修 / 概览"]
  end

  DB[("MySQL 8.0<br/>InnoDB / utf8mb4<br/>(Flyway 自动建表)")]

  Nginx --> Portal
  Nginx --> Admin
  Nginx --> Assets
  Nginx -->|"/api/v1/**"| Sec
  Sec --> Sys
  Sec --> Led
  Sec --> Eqp
  Sys --> DB
  Led --> DB
  Eqp --> DB
```

**为什么这样选型？**
- **同源部署**：门户、工作台和 API 都在同一域名下，不需要复杂的 CORS 配置，HttpOnly 会话 Cookie 天然安全可靠。
- **模块化单体而非微服务**：对高校融媒体中心这种规模的系统来说，单体应用 + 清晰包边界（`common` / `config` / `security` / `system` / `ledger` / `equipment`）既保证代码高内聚，又让部署和排查故障极其简单。
- **双部署形态**：
  - **推荐**：Docker Compose（`hdqn-mysql` + `hdqn-backend` + `hdqn-nginx`），一条命令启动全栈。
  - **备选**：裸机 `systemd` + Nginx 单 Jar（通过 `tools/build-all.sh` 把前端产物打包进 `hdqn-platform.jar`）。

---

## 3. 仓库目录全景

```text
henu youth/
├── frontend/                     # 统一前端工程（Vite MPA 双入口）
│   ├── index.html                # 【入口 1】公开门户首页 (/)
│   ├── app/index.html            # 【入口 2】工作平台 SPA (/app/)
│   ├── public/fonts/             # 本地化字体子集 (208 个文件，fonts.css + .woff2)
│   ├── src/
│   │   ├── portal/               # 门户专属样式与交互（不引入 AntD / React）
│   │   │   ├── main.ts           # 动效、按需启动的光标跟随、3.9s 开屏控制
│   │   │   └── portal.css        # 门户完整视觉样式
│   │   ├── main.tsx              # 工作平台入口（AntD ConfigProvider + 中文主题）
│   │   ├── App.tsx               # 侧边栏布局 + 登录态检查 + 路由挂载
│   │   ├── router/
│   │   │   ├── routes.tsx        # 声明式单一数据源路由表（菜单与路由同源）
│   │   │   └── RequireRole.tsx   # 角色权限守卫（无权显示 403 页面）
│   │   ├── components/common/    # ErrorBoundary、ForbiddenPage、EChart、ImportModal 等
│   │   ├── api/                  # 统一 Fetch 封装（http.ts）与各域接口函数
│   │   ├── context/              # AuthContext 登录态与角色快捷判断
│   │   ├── pages/                # 13 个页面（auth / ledger / equipment / system）
│   │   └── types/                # 与后端 record DTO 严格对应的 TypeScript 类型
│   └── vite.config.ts            # Vite MPA 双入口、分包与开发期 /app/** 回退插件
├── backend/                      # Spring Boot 3.5.16 + Java 17 后端工程
│   ├── mvnw / mvnw.cmd           # 标准 Maven Wrapper（Maven 3.9.9，无需预装 mvn）
│   ├── .mvn/wrapper/             # Wrapper 版本配置（only-script，零二进制 jar）
│   ├── pom.xml                   # 依赖管理与 -Pdev 本地免 MySQL 预览 Profile
│   ├── Dockerfile                # 多阶段构建（temurin-17）
│   └── src/
│       ├── main/java/cn/edu/henu/hdqn/
│       │   ├── common/           # 统一响应、分页、全局异常、时钟、SQL 错误工具
│       │   ├── config/           # 属性绑定、拦截器注册、SPA 回退、首次初始化
│       │   ├── security/         # BCrypt、HMAC Cookie、IP 限流、@RequireRole
│       │   ├── system/           # user / dict / audit
│       │   ├── ledger/           # article / plan / event / meta / stats
│       │   └── equipment/        # device / borrow / repair / dashboard
│       ├── main/resources/
│       │   ├── application.yml       # 生产配置（MySQL 8）
│       │   ├── application-dev.yml   # 本地预览配置（H2 内存库 MySQL 模式）
│       │   └── db/migration/V1__init_schema.sql
│       └── test/java/cn/edu/henu/hdqn/   # JUnit 5 集成测试（3 类 4 用例）
├── deploy/                       # Docker Compose、Nginx、systemd 与运维脚本
├── tools/                        # 一体化单 Jar 打包脚本（build-all.sh / .ps1）
├── docs/
│   ├── ARCHITECTURE.md           # 架构规范速览
│   ├── DEPLOY_UBUNTU_2204.md     # Ubuntu 22.04 部署与运维手册
│   ├── PROJECT_GUIDE.md          # 本文档（人类阅读版）
│   └── AI_CONTEXT.md             # 机器友好上下文（AI 协作版）
└── AGENTS.md                     # Coding Agent 自动读取的项目入口约定
```

---

## 4. 四大模块业务详解

### 4.1 公开门户（`/`）及未来演进动态内容站路线

门户目前采用 **Vite MPA 独立轻量入口**架构：
- **零体积污染**：构建后 `dist/index.html` 只引用 `portal.js`（约 5 KB）和 `portal.css`（约 29 KB）以及本地化字体，**完全不加载** React、Ant Design、ECharts 或 xlsx。
- **体验细节**：
  - 每次打开或刷新都会播放约 3.9 秒的品牌开屏动画（支持点击、滚轮、触摸、按键跳过，并带有 `prefers-reduced-motion` 无障碍支持和 3s/6.2s 兜底）。
  - 光标跟随动效仅在鼠标移动时唤醒 `requestAnimationFrame`，静止后自动休眠，不浪费 CPU 与电量。
  - 所有字体子集本地存放在 `public/fonts/`，不依赖任何境外 CDN，内网也能秒开。
  - Nginx 对 `/assets/` 和 `/fonts/` 配置了 30 天 `public, immutable` 强缓存，二次访问几乎零字体流量。

**未来如何平滑演进为动态内容站？**
因为门户已经在 `frontend/` 工程里，演进路径非常清晰：
1. **后端新增公开只读接口**：在 `WebConfig` 的拦截器白名单中加入 `/api/v1/public/**`，例如 `GET /api/v1/public/articles`（只返回已发布且标记对外展示的推文）或 `GET /api/v1/public/announcements`。
2. **门户按需动态渲染**：
   - 若只是展示最新动态/招新通知/统计数字：直接在 `src/portal/main.ts` 中复用 `src/api/http.ts` 拉取 JSON 并局部更新 DOM，保持极低首屏体积。
   - 若将来需要复杂的栏目页、文章详情页、筛选搜索：可在 `frontend/src/portal/` 中新增轻量 React 入口（**仍不引入 AntD/ECharts**），挂载到门户的指定容器即可。
3. **如需 SEO 强需求**：再单独评估是否将公开门户拆出 SSR（如 Astro），后台 `/app/` 完全不受影响。

### 4.2 工作台账（`/app/ledger/**`）

服务于日常内容生产与活动排班：
- **工作概览**：统计已发布推文数量、待排版数、近期计划、活动场次及按月/按人员的 ECharts 可视化图表。
- **推文台账**：记录标题、状态（草稿/已发布等）、链接、发布人、排版、文案、摄影、来源、发布日期、备注；支持批量删除与 Excel 导入/导出。
- **工作计划**：管理每周选题与排版计划，支持与一条推文建立**一对一单向关联**（`ledger_articles.plan_id`）。**删掉计划时不会删掉推文**，数据库外键 `ON DELETE SET NULL` 会自动解除绑定。
- **大型活动**：登记活动日期、地点、总负责人、主机位、副机位、文案、排版、剪辑与值班安排，同样支持 Excel 导入。

### 4.3 设备管家（`/app/equipment/**`）

管理摄影器材、电脑、音频灯光等资产全生命周期：

```mermaid
stateDiagram-v2
  [*] --> available: 录入新设备
  available --> borrowed: 借出审批通过 (或管理/库管直接借出)
  borrowed --> available: 归还确认
  available --> repairing: 提交故障报修
  borrowed --> repairing: 归还发现故障 / 报修
  repairing --> available: 维修完成 (resolve)
  available --> retired: 设备报废 (retire)
  retired --> [*]
```

- **普通成员（`user`）**：可浏览设备台账与详情、查看自己的借用记录、提交借出申请（状态为 `pending`，待审批）、取消待审批申请、归还本人借用的设备、提交故障报修。
- **设备库管（`manager`）与管理员（`admin`）**：额外拥有设备增改删/报废/导入、直接借出、审批/驳回借出申请、逾期督办、处理报修的权限。
- **设备详情页**：路径为 `/app/equipment/devices/:id`，在菜单中隐藏（`hideInMenu: true`），但侧边栏会自动高亮「设备台账」。

### 4.4 系统管理与安全机制（`/app/system/**`）

| 能力 | `admin`（管理员） | `manager`（设备库管） | `user`（普通用户） |
| --- | :---: | :---: | :---: |
| 工作台账：查看全部 | ✅ | ✅ | ✅ |
| 工作台账：增改删 / 批量删 | 全部记录 | 仅自己录入 | 仅自己录入 |
| 设备管家：设备 CRUD / 报废 / 导入 | ✅ | ✅ | ❌（仅查看） |
| 设备管家：借出申请 | 直接生效 | 直接生效 | 待审批 |
| 设备管家：审批 / 驳回 / 逾期 / 维修处理 | ✅ | ✅ | ❌（仅归还本人） |
| 设备管家：删除报修记录 | ✅ | ❌ | ❌ |
| 系统管理：基础字典 / 用户管理 | ✅ | ❌ | ❌ |
| 系统管理：审计日志 | 全部模块 | 仅设备模块 | ❌ |

**安全设计亮点**：
- **口令存储**：标准 `BCryptPasswordEncoder` 强哈希（只接受 `$2` 前缀哈希）。
- **无状态会话**：`hdqn_session` Cookie 采用 HMAC-SHA256 签名，开启 `HttpOnly` 与 `SameSite=Lax`；生产反代 HTTPS 时 `APP_COOKIE_SECURE=auto` 自动依据 `X-Forwarded-Proto` 开启 `Secure`。
- **防爆破限流**：按客户端 IP 进行滑动窗口登录失败限流（默认 10 分钟内最多 10 次失败）。
- **审计追踪**：登录、改密、台账变更、设备借还与维修、用户字典管理均写入 `audit_logs`。

---

## 5. 数据库范式设计（Flyway V1）

所有建表语句位于 [V1__init_schema.sql](../backend/src/main/resources/db/migration/V1__init_schema.sql)，共 **11 张表**（3 张字典表 + 用户表 + 审计日志表 + 3 张工作台账表 + 3 张设备管家表），全部遵循 MySQL 8.0 InnoDB `utf8mb4` 规范，并且**严禁方言专有 SQL 函数**（如 `DATE_FORMAT`、`FIND_IN_SET`、`julianday`），因此生产 MySQL 8 与测试 H2 MySQL 模式行为一致。

```mermaid
erDiagram
  departments ||--o{ users : "belongs_to"
  departments ||--o{ equipment_borrows : "dept"
  users ||--o{ ledger_plans : "owns"
  users ||--o{ ledger_articles : "owns"
  users ||--o{ ledger_events : "owns"
  ledger_plans ||--o| ledger_articles : "plan_id UNIQUE (ON DELETE SET NULL)"
  equipment_categories ||--o{ equipment_devices : "category"
  equipment_locations ||--o{ equipment_devices : "location"
  equipment_devices ||--o{ equipment_borrows : "device"
  equipment_devices ||--o{ equipment_repairs : "device"
  users ||--o{ equipment_borrows : "applicant / approver"
  users ||--o{ equipment_repairs : "reporter"
```

**关键范式取舍**：
1. **单向外键消除冗余**：`ledger_articles.plan_id` 既设 `UNIQUE` 又设 `ON DELETE SET NULL`，不再在 `ledger_plans` 里反向存 `article_id`，彻底避免两边数据不一致。
2. **不存借用人冗余姓名**：`equipment_borrows` 只保存 `applicant_id` / `approver_id`，查询时统一 `JOIN users` 获取最新姓名。
3. **统一主键回填**：所有 `Repository` 使用 `new String[]{"id"}` 获取自增主键，避免不同 JDBC 驱动返回多列导致 `GeneratedKeyHolder` 异常。

---

## 6. 前端工程化设计

1. **声明式单一数据源路由表（[routes.tsx](../frontend/src/router/routes.tsx)）**：
   - 过去新增一个页面需要同时改 `App.tsx` 的静态 import、菜单数组、高亮匹配数组、`<Route>` 列表 4 个地方。
   - 现在只需在 `APP_ROUTES` 里添加一条配置，侧边栏菜单、选中高亮、懒加载和权限守卫全部自动生成。
2. **路由级懒加载（`React.lazy` + `Suspense`）**：
   - 12 个工作台页面全部拆分为独立 JS Chunk，首屏只需下载外壳 + 当前页面，不会一口气拉取全部业务代码。
3. **全局 `ErrorBoundary` 与显式 `403` 页面**：
   - 某个页面运行报错时不会白屏崩掉整个系统，而是展示友好的错误恢复界面；切换路由会自动重置错误状态。
   - 无权限访问受保护路由（如普通用户手输 `/app/system/users`）时，明确展示 `403` 页面而非静默跳走。

---

## 7. 本地开发与生产部署

### 7.1 本地免 MySQL 快速预览（推荐新手体验）

前提：本机安装 **Node 20+** 与 **JDK 17+**（后端自带 `./mvnw` / `mvnw.cmd`，**无需额外安装 Maven**）。

1. 构建前端（含门户 + 工作台）：
   ```bash
   cd frontend && npm ci && npm run build
   ```
2. 同步产物到后端静态资源目录并打包 `-Pdev`（包含内存 H2 数据库）：
   - Windows PowerShell：
     ```powershell
     Copy-Item "frontend\dist\*" "backend\src\main\resources\static\" -Recurse -Force
     cd backend
     .\mvnw.cmd -B -Pdev -DskipTests package
     java -jar target\hdqn-platform.jar --spring.profiles.active=dev
     ```
   - Linux / macOS：
     ```bash
     cp -r frontend/dist/* backend/src/main/resources/static/
     cd backend
     ./mvnw -B -Pdev -DskipTests package
     java -jar target/hdqn-platform.jar --spring.profiles.active=dev
     ```
3. 浏览器打开：
   - 门户首页：`http://127.0.0.1:8080/`
   - 工作平台：`http://127.0.0.1:8080/app/`（首次启动默认管理员：`admin` / `HdqnAdmin2026`）

### 7.2 前后端分离热更新开发

1. 终端 1 启动后端（dev 内存库或本地 MySQL）：`./mvnw spring-boot:run -Pdev -Dspring-boot.run.profiles=dev`
2. 终端 2 启动前端：`cd frontend && npm run dev`（访问 `http://127.0.0.1:5173/` 或 `http://127.0.0.1:5173/app/`，`/api` 自动代理到 `127.0.0.1:8080`）。

### 7.3 Ubuntu 22.04 生产部署

请直接查阅 [docs/DEPLOY_UBUNTU_2204.md](./DEPLOY_UBUNTU_2204.md)。核心只需 3 步：
1. 复制并修改 `deploy/.env.example` → `deploy/.env`（务必修改所有密码与 `APP_SECRET`）。
2. 执行 `bash deploy/scripts/deploy-ubuntu.sh`。
3. 执行 `bash deploy/scripts/api-smoke.sh` 进行冒烟验收。

---

## 8. 二次开发实战：如何新增一个业务模块？

假设未来要在「工作台账」或新分组下增加一个「值班表（Schedules）」模块，只需按以下 6 步走：

1. **数据库迁移**：在 `backend/src/main/resources/db/migration/` 新增 `V2__add_schedules.sql`（**永远不要修改已上线的 `V1`**），注意使用方言无关 SQL。
2. **后端四件套**：在 `cn.edu.henu.hdqn.<domain>.schedule` 下创建 `ScheduleDtos`（Java `record`）、`ScheduleRepository`（`JdbcTemplate` + `new String[]{"id"}`）、`ScheduleService`（含权限校验与 `AuditService` 写审计日志）、`ScheduleController`（`@RequestMapping("/api/v1/...")`，返回 `ApiResponse<T>` / `PageResponse<T>`，加 `@RequireRole`）。
3. **前端类型与接口**：在 `frontend/src/types/` 增加 TS interface（严格 `camelCase`），在 `frontend/src/api/` 增加对应请求函数。
4. **前端页面组件**：在 `frontend/src/pages/` 新建 `SchedulesPage.tsx`（使用 `export default`）。
5. **注册路由（仅需改 1 个文件）**：在 [frontend/src/router/routes.tsx](../frontend/src/router/routes.tsx) 的 `APP_ROUTES` 中添加一条 `lazy(() => import(...))` 配置——菜单、选中态、懒加载与权限守卫全部自动生效。
6. **测试与校验**：
   - 前端：`npm run typecheck && npm run lint && npm run build`
   - 后端：`./mvnw -B test`（补充 JUnit 5 集成测试）
