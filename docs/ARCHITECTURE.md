# 架构与统一规范说明

## 1. 统一模块边界

后端采用 **Modular Monolith（模块化单体）**，所有模块共享 `cn.edu.henu.youth` 根包与同一个 MySQL 8 数据库（由 Flyway `V1__init_schema.sql` 统一版本管理）：

- `common`：`ApiResponse<T>`（统一 `{ code, message, data }`）、`ApiException`、`GlobalExceptionHandler`、`ClockService`、`Texts`、`SqlErrors`。
- `security`：`PasswordService`（BCrypt 为主，兼容旧版 Node `scrypt$salt$hex` 并在登录成功后自动升级）、`SessionService`（HttpOnly HMAC-SHA256 Cookie）、`LoginRateLimiter`、`AuthInterceptor`、`@RequireRole` + `RoleInterceptor`。
- `system`：`users`（三角色统一账号）、`dicts`（部门 / 设备分类 / 存放位置）、`audit_logs`（按 `module` 区分 `auth` / `ledger` / `equipment` / `system`，支持字段级 before/after JSON 快照）。
- `ledger`：`ledger_articles`、`ledger_plans`、`ledger_events`、实时统计 `/api/v1/ledger/stats`、自动补全 `/api/v1/ledger/meta`。
- `equipment`：`equipment_devices`、`equipment_borrows`、`equipment_repairs`、概览仪表盘 `/api/v1/equipment/dashboard`。

## 2. 数据库方言无关原则

所有 `JdbcTemplate` 查询均严禁绑定 MySQL 专有函数（如 `DATE_FORMAT`、`FIND_IN_SET`、`DATEDIFF`）或 SQLite 专有函数（如 `julianday`、`strftime`）：

- 按月筛选：统一由 Java 传入 `month.atDay(1)` 与 `month.plusMonths(1).atDay(1)`，SQL 使用 `date_col >= ? AND date_col < ?`。
- 多人署名精确匹配：统一使用 `CONCAT(',', COALESCE(col, ''), ',') LIKE ?`（参数 `"%," + person + ",%"`）。
- 逾期判断与天数：由 `ClockService.today()` 比较并在 Java 侧计算 `ChronoUnit.DAYS.between`。

因此后端可以在 **MySQL 8.0（生产）** 与 **H2 MySQL 模式（JUnit 5 自动化测试）** 上零差异运行。

## 3. 核心 API 路径清单（`/api/v1`）

- 公共：
  - `GET /api/v1/health`
- 认证：
  - `POST /api/v1/auth/login`、`POST /api/v1/auth/logout`
  - `GET /api/v1/auth/me`、`PUT /api/v1/auth/me/password`
- 工作台账：
  - `GET/POST /api/v1/ledger/articles`、`PUT/DELETE /api/v1/ledger/articles/{id}`、`POST /bulk-delete`、`POST /import`
  - `GET/POST /api/v1/ledger/plans`、`PUT/DELETE /api/v1/ledger/plans/{id}`、`POST/DELETE /{id}/link`、`POST /bulk-delete`、`POST /import`
  - `GET/POST /api/v1/ledger/events`、`PUT/DELETE /api/v1/ledger/events/{id}`、`POST /import`
  - `GET /api/v1/ledger/stats`、`GET /api/v1/ledger/meta`
- 设备管家：
  - `GET /api/v1/equipment/dashboard`
  - `GET/POST /api/v1/equipment/devices`、`GET/PUT/DELETE /devices/{id}`、`POST /devices/{id}/retire`、`GET /options`、`GET /status-counts`、`POST /import`
  - `GET/POST /api/v1/equipment/borrows`、`GET /mine`、`GET /overdue`、`POST /{id}/approve|reject|return|cancel`
  - `GET/POST /api/v1/equipment/repairs`、`POST /{id}/resolve`、`DELETE /{id}`
- 系统管理：
  - `GET/POST /api/v1/system/users`、`PUT/DELETE /users/{id}`、`POST /users/{id}/reset-password`
  - `GET/POST /api/v1/system/dicts/{type}`、`PUT/DELETE /dicts/{type}/{id}`
  - `GET /api/v1/system/logs`
