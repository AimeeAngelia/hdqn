# 架构与规范说明（`cn.edu.henu.hdqn`）

> 详细业务讲解请见 [PROJECT_GUIDE.md](./PROJECT_GUIDE.md)，面向 AI 协作的结构化上下文请见 [AI_CONTEXT.md](./AI_CONTEXT.md)。

## 1. 设计原则

- **零历史包袱**：无旧库迁移脚本、无 SCrypt/BouncyCastle、无 `SNAKE_CASE` 命名妥协、无旧项目归档。
- **Vite MPA 双入口统一前端**：`frontend/index.html`（公开门户 `/`）与 `frontend/app/index.html`（统一登录与多系统工作台 `/app/`）共工程、共构建；门户完全隔离 React/AntD/ECharts/xlsx，工作台采用 `React.lazy` 懒加载、全局 `ErrorBoundary` 与声明式路由表（`src/router/routes.tsx`）。
- **统一登录入口 + 账号驱动分流隔离**：登录成功后依据账号的 `superAdmin` 与 `systemRoles` 自动进入对应工作台（单系统成员直达所属系统且看不到其他系统；多系统或总系统管理员通过侧边栏顶部系统切换器切换）。
- **分级治理（总系统管理员 vs 子系统管理员）**：
  - `users.is_super_admin` 标识总系统管理员（`/admin/` 总控台）；
  - `user_system_roles` 将人员精确绑定到各子系统与角色（`ledger`: `admin`/`member`；`equipment`: `admin`/`manager`/`member`；`weekly`: `admin`/`editor`/`dept_reporter`/`college_reporter`）；
  - 跨系统共享账号受防误删、防全局停用、防跨系统改密保护，子管理员仅可调整本系统角色或「移出本系统」；
  - 字典按归属域分级：`departments` 全局公共（仅总管可改），`planCategories` 归台账，`categories`/`locations` 归设备，`committeeUnits`/`colleges` 归团团周历；
  - `audit_logs.system_code` 实现按子系统严格隔离的审计日志视图。
- **全栈强类型 camelCase**：后端控制器统一返回 `ApiResponse<T>` / `PageResponse<T>`（Java `record` DTO，零 `Map<String, Object>` 业务响应）。
- **范式化 19 表结构（`V1__init_schema.sql`）**：`systems`、`departments`、`plan_categories`、`equipment_categories`、`equipment_locations`、`weekly_committee_units`、`weekly_colleges`、`users`、`user_system_roles`、`audit_logs`、`ledger_plans`、`ledger_articles`（单向 `plan_id UNIQUE ON DELETE SET NULL`）、`ledger_events`、`equipment_devices`、`equipment_borrows`、`equipment_repairs`、`weekly_issues`、`weekly_files`、`weekly_activities`。
- **数据库方言无关 SQL**：兼容 MySQL 8.0 生产与 H2 MySQL 测试模式，所有 `PreparedStatement` 主键回填使用 `new String[]{"id"}`。

## 2. 统一 API 路径清单（`/api/v1`）

- 公共：`GET /api/v1/health`、`GET /api/v1/setup/status`、`POST /api/v1/setup/complete`（仅空库可用）
- 认证：`POST /api/v1/auth/login`、`POST /api/v1/auth/logout`、`GET /api/v1/auth/me`、`PUT /api/v1/auth/me/password`
- 平台与分级系统管理：
  - `GET /api/v1/system/catalog`（已登录）、`GET /api/v1/system/overview`（总管）
  - `GET /api/v1/system/ops/info`、`GET/PUT /api/v1/system/ops/settings`（总管）
  - `POST /api/v1/system/ops/db/test|switch`、`DELETE /api/v1/system/ops/db/override`、`POST /api/v1/system/ops/restart`（总管）
  - `GET/POST /api/v1/system/ops/backups`、`GET/DELETE /backups/{file}`、`POST /backups/{file}/restore`、`POST /backups/restore-upload`（总管）
  - `GET/POST /api/v1/system/users?scope=admin|ledger|equipment|weekly`、`PUT/DELETE /{id}?scope=`、`POST /{id}/reset-password?scope=`、`POST/DELETE /bind?scope=`（绑定/移出）
  - `GET/POST /api/v1/system/dicts/{type}`、`PUT/DELETE /{id}`（`type`: `departments` / `planCategories` / `categories` / `locations` / `committeeUnits` / `colleges`）
  - `GET /api/v1/system/logs?scope=admin|ledger|equipment|weekly`
- 工作台账（`@RequireSystem("ledger")`）：
  - `GET/POST /api/v1/ledger/articles`、`PUT/DELETE /{id}`、`POST /bulk-delete`、`POST /import`
  - `GET/POST /api/v1/ledger/plans`、`PUT/DELETE /{id}`、`POST/DELETE /{id}/link`、`POST /bulk-delete`、`POST /import`
  - `GET/POST /api/v1/ledger/events`、`PUT/DELETE /{id}`、`POST /import`
  - `GET /api/v1/ledger/stats`、`GET /api/v1/ledger/meta`
- 设备管家（`@RequireSystem("equipment")`）：
  - `GET /api/v1/equipment/dashboard`
  - `GET/POST /api/v1/equipment/devices`、`GET/PUT/DELETE /{id}`、`POST /{id}/retire`、`GET /options`、`GET /status-counts`、`POST /import`
  - `GET/POST /api/v1/equipment/borrows`、`GET /mine`、`GET /overdue`、`POST /{id}/approve|reject|return|cancel`
  - `GET/POST /api/v1/equipment/repairs`、`POST /{id}/resolve`、`DELETE /{id}`
- 团团周历（`@RequireSystem("weekly")`）：
  - `GET /api/v1/weekly/dashboard?issueId=`（自主申报统计，仅含已参与单位及数量）
  - `GET/POST /api/v1/weekly/issues`、`GET /active`、`PUT/DELETE /{id}`、`POST /{id}/status`
  - `GET/POST /api/v1/weekly/activities`、`POST /export-query`（多条件 Excel 导出检索）、`GET/PUT/DELETE /{id}`、`POST /{id}/review`、`POST /reorder`、`POST /import`
  - `POST /api/v1/weekly/files`（multipart 图片上传）、`GET /api/v1/weekly/files/{id}`
