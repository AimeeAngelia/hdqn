# HDQN Platform — AI / Coding Agent Context

Dense machine-oriented reference for LLMs and coding agents. For human prose, see [PROJECT_GUIDE.md](./PROJECT_GUIDE.md).

## 1. Identity & Runtime Stack

- **Name**: 河南大学青年融媒体中心综合管理平台 (`hdqn-platform`, v2.0.0)
- **Root Package**: `cn.edu.henu.hdqn` (`groupId=cn.edu.henu`, `artifactId=hdqn-platform`)
- **Backend**: Spring Boot `3.5.16`, Java `17` target, `JdbcTemplate`, Flyway, `mysql-connector-j`, `spring-security-crypto` (`BCryptPasswordEncoder`), Maven Wrapper (`./mvnw`, `.\mvnw.cmd`, Maven `3.9.9`, `only-script`). H2 runtime ONLY under Maven profile `-Pdev`.
- **Frontend**: `hdqn-platform-web`, **Vite 5 MPA** (`base: '/'`), React `18.3.1`, TypeScript `~5.6.3` (`strict: true`), React Router `6.28.0`, Ant Design `5.22.2`, ECharts `5.5.1`, `xlsx` `0.18.5`, ESLint `9` (`--max-warnings 0`).
- **Database**: MySQL `8.0` (`utf8mb4` / `utf8mb4_0900_ai_ci`, `+08:00`) OR SQLite (`org.xerial:sqlite-jdbc:3.49.1.0`, WAL + FK pragmas, `classpath:db/migration-sqlite`); tests use H2 MySQL mode + real SQLite (`SqliteIntegrationTest`).
- **Target OS**: Ubuntu `22.04` LTS (Docker Compose primary via interactive `deploy/scripts/deploy-ubuntu.sh`; bare-metal `systemd` fallback).

## 2. Hard Invariants (NEVER Violate)

1. Package name is strictly **`cn.edu.henu.hdqn`**. Zero legacy compatibility (no SCrypt, no `SNAKE_CASE`, no `archive/`).
2. All API responses use Java `record` DTOs inside `ApiResponse<T>` / `PageResponse<T>` in pure `camelCase` (no `Map<String, Object>` responses).
3. Dialect-neutral SQL (compatible with MySQL 8.0 and H2 MySQL mode). Always use `new String[]{"id"}` for `PreparedStatement` generated keys.
4. Keep `ledger_articles.plan_id` unidirectional (`UNIQUE`, `ON DELETE SET NULL`). Do NOT add `article_id` to `ledger_plans` or `borrower_name`/`condition_out` to `equipment_borrows`.
5. Never mutate `V1__init_schema.sql` once deployed in production; add `V2__*.sql` for future schema changes.
6. **Multi-system RBAC model**:
   - Unified login entry (`/app/`, `POST /api/v1/auth/login`) with `hdqn_session` HttpOnly HMAC-SHA256 cookie.
   - `users.is_super_admin` grants full access to `admin`, `ledger`, `equipment`, `weekly`.
   - `user_system_roles (user_id, system_code, role)` binds non-super-admins to business systems (`ledger`: `admin`/`member`; `equipment`: `admin`/`manager`/`member`; `weekly`: `admin`/`editor`/`dept_reporter`/`college_reporter`).
   - Users with `superAdmin=false` and empty `systemRoles` are rejected at login with HTTP `403`.
   - Annotate every business controller with `@RequireSystem("<system>")` and privileged methods with `roles = {...}`. Never reintroduce global single-role `@RequireRole`.
   - Scoped user management (`?scope=admin|ledger|equipment|weekly`): sub-admins CANNOT see/edit/reset/delete `superAdmin` accounts; for cross-system shared accounts (`systemRoles.size() > 1`), sub-admins may ONLY update the role inside their own scope or unbind (`DELETE /bind?scope=`).
   - Scoped dicts: `departments` is `global` (read-only for sub-systems, write ONLY by `superAdmin`); `planCategories` is owned by `ledger`; `categories` & `locations` are owned by `equipment`; `committeeUnits` & `colleges` are owned by `weekly`.
   - Scoped audit logs: every `audit.log(...)` call takes `(systemCode, module, user, ...)`. Queries require `?scope=admin|ledger|equipment|weekly` (`ledger` admin -> `ledger`, `equipment` admin/manager -> `equipment`, `weekly` admin/editor -> `weekly`, `superAdmin` -> all).
7. **Vite MPA isolation**:
   - `frontend/index.html` (`/`) → `src/portal/main.ts` + `portal.css` + `/fonts/fonts.css`. MUST stay completely free of `react`, `antd`, `echarts`, and `xlsx`.
   - `frontend/app/index.html` (`/app/`) → `src/main.tsx`.
   - **DO NOT modify, shorten, or disable** the ~3.9s portal intro animation.
8. Register all `/app/*` routes ONLY in `frontend/src/router/routes.tsx` (`APP_ROUTES`, lazy imports) and systems in `frontend/src/router/systems.ts`. Sidebar menu, active key, system switcher, and `<RequireSystemAccess>` derive from them.
9. Shell scripts (`*.sh`, `backend/mvnw`) MUST keep LF line endings and Git mode `100755`.

## 3. Repository Map

### Backend (`backend/src/main/java/cn/edu/henu/hdqn/`)
- `common/` — `ApiResponse`, `PageResponse`, `ApiException`, `GlobalExceptionHandler`, `ClockService`, `SqlErrors`, `Texts`.
- `config/` — `AppProperties`, `WebConfig`, `SpaFallbackFilter` (`/assets/`, `/fonts/`, `/app/assets/` exempt from SPA fallback), `HealthController`, `InitialAdminRunner` (seeds `systems`, 4 dicts, initial `superAdmin` `admin`).
- `security/` — `SystemRegistry`, `RequireSystem`, `AuthUser` (`superAdmin`, `systemRoles`, `accessibleSystems`), `AuthInterceptor`, `RoleInterceptor`, `AuthController`, `SessionService`, `PasswordService`, `LoginRateLimiter`, `ClientIp`.
- `system/catalog/` — `SystemCatalogRepository` (`listEnabled`, `listAll`, `setEnabled`, `updateMeta`), `SystemCatalogController` (`GET /system/catalog`, `GET /system/overview`).
- `system/settings/` — `PlatformSettingsRepository`, `PlatformSettingsService`, `SetupController` (`GET /api/v1/setup/status`, `POST /api/v1/setup/complete`, excluded from auth interceptors).
- `system/ops/` — `@RequireSystem("admin")`: `SystemOpsDtos` (pure `record`s), `DatabaseBackupService` (pure-Java ZIP export/restore for all 20 tables + optional uploads + SHA-256 + auto safety snapshot), `SystemOpsService` (DB test/switch + `db-override.properties` + Flyway migrate + graceful restart), `SystemOpsController` (`/api/v1/system/ops/**`).
- `system/user/` — `UserView`, `UserRepository`, `UserService`, `UserController` (scoped CRUD, `POST/DELETE /bind`, `reset-password`).
- `system/dict/` — `DictRepository` (ownerScope enforcement), `DictService`, `DictController`.
- `system/audit/` — `AuditLogView` (`systemCode`), `AuditRepository`, `AuditService`, `AuditController`.
- `ledger/` — `@RequireSystem("ledger")`: `article/`, `plan/`, `event/`, `meta/` (merges `planCategories` dict), `stats/`. Ownership checks use `user.isLedgerAdmin()`.
- `equipment/` — `@RequireSystem("equipment")`: `device/` (write requires `admin`/`manager`), `borrow/` (approve/reject requires `admin`/`manager`; list/overdue/return/cancel scoped for `member`), `repair/` (resolve requires `admin`/`manager`; delete requires `admin`), `dashboard/`.
- `weekly/` — `@RequireSystem("weekly")`: `file/` (image upload/download `<= 10MB` under `${UPLOAD_DIR}/weekly/yyyy-MM/`), `issue/` (CRUD & status workflow), `activity/` (structured Row 2 fields, voluntary submission, role-locked `school`/`college`, reporter isolation, review/reorder/batch import, `POST /export-query` multi-condition export query capped at 2000 rows), `dashboard/` (totals with `participatingSchoolUnits`/`participatingCollegeUnits`, only-participating `schoolUnitStats`/`collegeUnitStats`, trend, campus distribution).
- Tests: `AuthAndRbacIntegrationTest`, `LedgerWorkflowIntegrationTest`, `EquipmentWorkflowIntegrationTest`, `WeeklyWorkflowIntegrationTest`, `SetupAndOpsIntegrationTest`.

### Frontend (`frontend/src/`)
- `portal/{main.ts,portal.css}` — Standalone portal (no React/AntD).
- `types/common.ts` — `SystemCode`, `BusinessSystemCode`, `SystemRole`, `Role`, `User`, `UserInput`, `DictType`, `AuditLog`, `PlatformOverview`.
- `api/system.ts` — Scoped user/bind/unbind, dict, catalog, overview, scoped audit log APIs.
- `context/AuthContext.tsx` — `isSuperAdmin`, `accessibleSystems`, `roleIn`, `hasSystemAccess`, `isSystemAdmin`, `isLedgerAdmin`, `isEquipmentAdmin`, `canManageEquipment`.
- `router/{systems.ts,routes.tsx,RequireSystemAccess.tsx}` — System metadata, default route resolver, single-source-of-truth route table across `admin` / `ledger` / `equipment`.
- `App.tsx` — Unified login gate, dynamic system switcher (only shown when `accessibleSystems.length > 1`), per-system role banner & menu, `ErrorBoundary` + `Suspense`.
- `pages/admin/{AdminOverviewPage.tsx,AdminSettingsPage.tsx}` — Super-admin console overview, site settings, DB test/switch/migrate, backup/restore, and server migration guide.
- `pages/setup/SetupWizardPage.tsx` — 3-step first-run web setup wizard gated by `GET /api/v1/setup/status`.
- `pages/system/{UsersPage.tsx,DictsPage.tsx,AuditLogsPage.tsx}` — Reusable scoped management pages accepting `{ scope: SystemCode }`.
- `context/ThemeContext.tsx` — Shared 3-mode theme (`light` / `dark` / `system`) synced via `localStorage['hdqn_theme']` across `/`, `/app/` login, workspace, AntD 5 `darkAlgorithm`, and ECharts.
- `components/weekly/WeeklyExportModal.tsx` — Multi-condition Excel export modal (15+ filters, live count & top-5 preview, 4 sheet-split modes, optional summary sheet, 27 selectable columns).
- `pages/ledger/*`, `pages/equipment/*`, `pages/weekly/*`, `pages/auth/LoginPage.tsx`.

## 4. Database Schema (`V1__init_schema.sql` + `V2__platform_settings.sql`, 20 tables)

| Table | Key Constraints |
| --- | --- |
| `platform_settings` | PK `setting_key`, `setting_value`, `updated_at` (Flyway V2) |
| `systems` | PK `code` (`ledger`, `equipment`, `weekly`) |
| `departments` | PK `id`, UK `name` (global dict) |
| `plan_categories` | PK `id`, UK `name` (`ledger` dict) |
| `equipment_categories` | PK `id`, UK `name` (`equipment` dict) |
| `equipment_locations` | PK `id`, UK `name` (`equipment` dict) |
| `weekly_committee_units` | PK `id`, UK `name` (`weekly` dict, 5 committee units) |
| `weekly_colleges` | PK `id`, UK `name` (`weekly` dict, 36 colleges/institutes) |
| `users` | PK `id`, UK `username`, `is_super_admin`, FK `department_id`, optional `default_unit_type`/`default_unit_id` |
| `user_system_roles` | PK `id`, UK `(user_id, system_code)`, FK `user_id ON DELETE CASCADE`, FK `system_code` |
| `audit_logs` | PK `id`, `system_code`, `module`, indexed by `created_at`, `system_code`, `module`, `username`, `action` |
| `ledger_plans` | PK `id`, FK `owner_id -> users(id)` |
| `ledger_articles` | PK `id`, UK `plan_id`, FK `plan_id -> ledger_plans(id) ON DELETE SET NULL`, FK `owner_id -> users(id)` |
| `ledger_events` | PK `id`, FK `owner_id -> users(id)` |
| `equipment_devices` | PK `id`, UK `code`, FK `category_id`, FK `location_id` |
| `equipment_borrows` | PK `id`, FK `device_id`, `applicant_id`, `department_id`, `approver_id` |
| `equipment_repairs` | PK `id`, FK `device_id`, `reporter_id` |
| `weekly_issues` | PK `id`, `week_label`, `date_range`, `status`, optional template fields (kept in V1 schema, unused in UI) |
| `weekly_files` | PK `id`, `original_name`, `content_type`, `storage_path`, FK `uploader_id -> users(id)` |
| `weekly_activities` | PK `id`, FK `issue_id ON DELETE CASCADE`, `level` (`school`/`college`), structured Row 2 fields, `signup_qr_file_id`, `posters_json`, `status`, `sort_order`, FK `owner_id` |

## 5. Verification Commands

```bash
cd frontend && npm run typecheck && npm run lint && npm run build
cd backend && ./mvnw -B test            # Windows: .\mvnw.cmd -B test
bash tools/build-all.sh                 # Windows: pwsh tools/build-all.ps1
bash tools/build-offline-bundle.sh      # Windows: pwsh tools/build-offline-bundle.ps1
bash install.sh                         # Interactive online/offline installer (Docker or systemd, SQLite or MySQL 8)
hdqn                                    # Installed global management CLI (/usr/local/bin/hdqn)
```
