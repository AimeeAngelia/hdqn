# 架构与规范说明（`cn.edu.henu.hdqn`）

## 1. 设计原则

- **零历史包袱**：彻底移除旧版 Node 服务归档、旧库迁移脚本、SCrypt 兼容依赖（BouncyCastle）、`/portal` 路由重定向与 `SNAKE_CASE` 命名妥协。
- **全栈强类型 camelCase**：后端所有控制器返回 `ApiResponse<T>` / `PageResponse<T>`（Java `record` DTO，零 `Map<String, Object>` 业务响应），前后端 JSON 统一使用标准 camelCase。
- **范式化单向外键数据库**：
  - `ledger_articles.plan_id` 设置唯一约束与外键 `REFERENCES ledger_plans(id) ON DELETE SET NULL`，消除双向外键冗余；删除计划时自动解绑关联推文。
  - `equipment_borrows` 移除冗余 `borrower_name` 快照列与无用 `condition_out` 列，统一 `JOIN users` 获取借用人姓名。
  - `ledger_plans`、`ledger_events` 移除无业务意义的 `source` 列。
- **数据库方言无关 SQL**：严禁使用 `DATE_FORMAT`、`FIND_IN_SET`、`julianday`、`DATEDIFF` 等专有函数，保证 MySQL 8 生产环境与 H2 MySQL 测试环境行为完全一致。

## 2. 统一 API 路径清单（`/api/v1`）

- 公共：`GET /api/v1/health`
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
  - `GET/POST /api/v1/equipment/devices`、`GET/PUT/DELETE /{id}`、`POST /{id}/retire`、`GET /options`、`GET /status-counts`、`POST /import`
  - `GET/POST /api/v1/equipment/borrows`、`GET /mine`、`GET /overdue`、`POST /{id}/approve|reject|return|cancel`
  - `GET/POST /api/v1/equipment/repairs`、`POST /{id}/resolve`、`DELETE /{id}`
- 系统管理：
  - `GET/POST /api/v1/system/users`、`PUT/DELETE /{id}`、`POST /{id}/reset-password`
  - `GET/POST /api/v1/system/dicts/{type}`、`PUT/DELETE /{id}`
  - `GET /api/v1/system/logs`
