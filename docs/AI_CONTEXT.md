# HDQN Platform — AI / Coding Agent Context

This file is a dense, machine-oriented architectural reference for LLMs and coding agents working in this repository. For human onboarding prose, see [PROJECT_GUIDE.md](./PROJECT_GUIDE.md).

## 1. Identity & Runtime Stack

- **Name**: 河南大学青年融媒体中心综合管理平台 (`hdqn-platform`, v2.0.0)
- **Backend Root Package**: `cn.edu.henu.hdqn` (`groupId=cn.edu.henu`, `artifactId=hdqn-platform`)
- **Backend Stack**: Spring Boot `3.5.16`, Java `17` target, `spring-boot-starter-web`, `spring-boot-starter-validation`, `spring-boot-starter-jdbc`, `JdbcTemplate` (no JPA/Hibernate), Flyway (`flyway-core`, `flyway-mysql`), `mysql-connector-j`, `spring-security-crypto` (`BCryptPasswordEncoder`), JUnit 5 + H2 (`test` scope; `runtime` scope only under `-Pdev`).
- **Build Tool**: Maven Wrapper in `backend/` (`./mvnw`, `.\mvnw.cmd`, Maven `3.9.9`, `only-script`).
- **Frontend Stack**: `hdqn-platform-web` (v2.0.0), **Vite 5 MPA** (`base: '/'`), React `18.3.1`, TypeScript `~5.6.3` (`strict: true`), React Router `6.28.0`, Ant Design `5.22.2` + `@ant-design/icons`, ECharts `5.5.1`, `xlsx` `0.18.5`, `dayjs`, ESLint `9` (`--max-warnings 0`). Node `>=20`.
- **Database**: MySQL `8.0` (InnoDB, `utf8mb4`, `utf8mb4_0900_ai_ci`, `+08:00`). Local preview/tests: H2 in-memory with `MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1`.
- **Target Production OS**: Ubuntu `22.04` LTS. Primary: Docker Compose (`hdqn-mysql`, `hdqn-backend`, `hdqn-nginx`). Fallback: bare-metal `systemd` single fat JAR + Nginx.

## 2. Hard Invariants (NEVER Violate)

1. **Package name**: Always `cn.edu.henu.hdqn`. Do not introduce legacy names (`youth`, `qingmei`).
2. **Zero legacy compatibility**: No SCrypt/BouncyCastle, no `SNAKE_CASE` Jackson config, no `/portal` redirects, no SQLite scripts, no `archive/` directories.
3. **Pure `camelCase` JSON contracts**: All HTTP DTOs are Java `record` types wrapped in `ApiResponse<T>` (`{code, message, data}`) or `PageResponse<T>` (`{items, total, page, pageSize}`). Do NOT return `Map<String, Object>` from business controllers.
4. **Dialect-neutral SQL**: Do NOT use `DATE_FORMAT`, `FIND_IN_SET`, `julianday`, `DATEDIFF`, or other MySQL-only / SQLite-only SQL functions. Keep queries compatible with both MySQL 8 and H2 MySQL mode.
5. **KeyHolder rule**: Always pass `new String[]{"id"}` to `connection.prepareStatement(sql, new String[]{"id"})` (never `Statement.RETURN_GENERATED_KEYS`) so H2 does not fail on multi-column generated keys.
6. **Flyway immutability**: Never mutate `V1__init_schema.sql` for schema evolution; add `V2__*.sql`, etc.
7. **Unidirectional 1:1 FK**: `ledger_articles.plan_id` has `UNIQUE` + `FOREIGN KEY REFERENCES ledger_plans(id) ON DELETE SET NULL`. Do NOT add `article_id` back to `ledger_plans`.
8. **Normalized borrows**: `equipment_borrows` has NO `borrower_name` or `condition_out` columns. Join `users` for applicant/approver names.
9. **Vite MPA isolation**:
   - Entry 1 (`frontend/index.html` → `/`): uses `frontend/src/portal/main.ts` + `portal.css` + `/fonts/fonts.css`. MUST NOT import `react`, `antd`, `@ant-design/icons`, `echarts`, or `xlsx`. Verify `frontend/dist/index.html` after build.
   - Entry 2 (`frontend/app/index.html` → `/app/`): uses `frontend/src/main.tsx` + `App.tsx`.
   - `base: '/'` means Vite emits `/assets/*` and copies `public/fonts/*` to `/fonts/*`. Keep `SpaFallbackFilter.java`, `deploy/nginx/docker.conf`, `deploy/nginx/ubuntu-host.conf`, `.gitignore`, and `tools/build-all.{sh,ps1}` synchronized on `/assets/` and `/fonts/`.
10. **Portal 3.9s intro animation**: DO NOT remove, shorten, or gate the portal intro animation (`1750ms` `intro-leave`, `2150ms` `intro-color`, `2650ms` `intro-lift` + `boot()`, `3900ms` DOM removal; `3000ms`/`6200ms` fallbacks; skip via `wheel`/`touchstart`/`keydown`/`click`; `prefers-reduced-motion` honored). It must play on every load/refresh.
11. **Single-source-of-truth frontend routing**: Register every `/app/*` page ONLY in `frontend/src/router/routes.tsx` (`APP_ROUTES`) using `React.lazy(() => import(...))` (all page files must have `export default`). Sidebar menu, active key matching, and `<RequireRole>` guards are derived automatically.
12. **Dev profile isolation**: H2 runtime dependency exists ONLY inside Maven profile `dev` (`-Pdev`) and `application-dev.yml`. Never move H2 into default `runtime` dependencies.
13. **Auth cookie & BCrypt**: `PasswordService` accepts only `$2*` BCrypt hashes. `SessionService` issues `hdqn_session` (`HttpOnly`, `SameSite=Lax`, HMAC-SHA256, `Secure` controlled by `app.cookie-secure`: `auto`/`always`/`never`).

## 3. Repository Ownership Map

### Backend (`backend/src/main/java/cn/edu/henu/hdqn/`)
- `HdqnPlatformApplication.java` — Spring Boot entrypoint.
- `common/` — `ApiResponse`, `PageResponse`, `ApiException`, `GlobalExceptionHandler`, `ClockService`, `SqlErrors`, `Texts`.
- `config/` — `AppProperties` (`app.*`), `WebConfig` (registers `AuthInterceptor` & `RoleInterceptor` on `/api/v1/**`, excludes `/health`, `/auth/login`, `/auth/logout`), `SpaFallbackFilter` (`/app`→301 `/app/`, `/app/**` without dot and not under `/app/assets/`, `/assets/`, `/fonts/` → forward `/app/index.html`), `HealthController`, `InitialAdminRunner` (seeds dicts if empty + creates `admin` if `users` empty).
- `security/` — `AuthController`, `AuthInterceptor`, `RoleInterceptor`, `@RequireRole`, `AuthUser`, `ClientIp`, `LoginRateLimiter`, `PasswordService`, `SessionService`.
- `system/` — `user/` (`UserController`, `UserService`, `UserRepository`, `UserView`), `dict/` (`DictController`, `DictService`, `DictRepository`), `audit/` (`AuditController`, `AuditService`, `AuditRepository`, `AuditLogView`, `AuditLogPageView`).
- `ledger/` — `article/`, `plan/`, `event/`, `meta/` (`MetaController`), `stats/` (`StatsController`).
- `equipment/` — `device/`, `borrow/`, `repair/`, `dashboard/` (`EquipmentDashboardController`).
- Tests (`backend/src/test/java/cn/edu/henu/hdqn/`): `AuthAndRbacIntegrationTest`, `LedgerWorkflowIntegrationTest`, `EquipmentWorkflowIntegrationTest`.

### Frontend (`frontend/`)
- `index.html` — Portal HTML (`/`); links `/fonts/fonts.css`, loads `/src/portal/main.ts`, inline SVG favicon.
- `app/index.html` — Admin SPA HTML (`/app/`); loads `/src/main.tsx`, inline SVG favicon.
- `public/fonts/` — 208 localized font files (`fonts.css` + `.woff2`).
- `vite.config.ts` — `base: process.env.VITE_BASE || '/'`, Rollup MPA inputs (`portal`, `app`), `manualChunks` (`react`, `antd`, `echarts`, `xlsx`), custom `appSpaFallback` dev middleware.
- `src/portal/{main.ts,portal.css}` — Standalone portal logic (idle-sleeping `rAF` cursor ring, scroll progress, gallery horizontal scroll, timeline fill, counters, 3.9s intro sequence).
- `src/main.tsx` — AntD `ConfigProvider` (zh_CN), `dayjs` zh-cn, `AntdApp`.
- `src/App.tsx` — Session boot check, `LoginPage` gate, `AuthProvider`, `BrowserRouter basename="/app"`, `Shell` with `ErrorBoundary` + `Suspense` + `Routes` driven by `APP_ROUTES`.
- `src/router/{routes.tsx,RequireRole.tsx}` — Single source of truth route table, `buildMenuItems(role)`, `resolveSelectedKey(pathname)`, RBAC guard rendering `ForbiddenPage` on mismatch.
- `src/components/common/{ErrorBoundary.tsx,ForbiddenPage.tsx,ChangePasswordModal.tsx,EChart.tsx,ImportModal.tsx}`.
- `src/api/{http.ts,auth.ts,ledger.ts,equipment.ts,system.ts}` — `request<T>()` prefixes `/api/v1`, sends `credentials: 'same-origin'`, dispatches `auth:expired` on HTTP 401.
- `src/types/{common.ts,ledger.ts,equipment.ts}` — TS mirrors of Java DTOs.
- `src/pages/` — `auth/LoginPage`, `ledger/{LedgerDashboardPage,ArticlesPage,PlansPage,EventsPage}`, `equipment/{EquipmentDashboardPage,DevicesPage,DeviceDetailPage,BorrowsPage,RepairsPage}`, `system/{DictsPage,UsersPage,AuditLogsPage}`.

### Deploy & Scripts
- `backend/Dockerfile` — Maven 3.9 build + Temurin 17 JRE runtime (non-root `hdqn`).
- `deploy/nginx/{Dockerfile,docker.conf,ubuntu-host.conf}` — `docker.conf` serves `/web/dist/` at `/usr/share/nginx/html/` with 30d immutable cache on `/assets/` and `/fonts/`, `no-store` on `/app/`, proxy `/api/` to `backend:8080`.
- `deploy/docker-compose.yml`, `deploy/.env.example`, `deploy/mysql/init.sql`.
- `deploy/systemd/{hdqn-platform.service,hdqn-platform.env.example}`.
- `deploy/scripts/{deploy-ubuntu.sh,backup-mysql.sh,api-smoke.sh,verify-ubuntu.sh}`.
- `tools/{build-all.sh,build-all.ps1}` — Single fat JAR build embedding `frontend/dist/*` into `backend/src/main/resources/static/`.

## 4. Database Schema Quick Reference (`V1__init_schema.sql`, 11 tables)

| Table | Key Constraints & Relations |
| --- | --- |
| `departments` | PK `id`, UK `name` |
| `equipment_categories` | PK `id`, UK `name` |
| `equipment_locations` | PK `id`, UK `name` |
| `users` | PK `id`, UK `username`, FK `department_id -> departments(id)`, `role` (`admin`/`manager`/`user`), `active` |
| `audit_logs` | PK `id`, indexed by `created_at`, `module`, `(entity, entity_id)`, `username`, `action` |
| `ledger_plans` | PK `id`, FK `owner_id -> users(id)` |
| `ledger_articles` | PK `id`, **UK `plan_id`**, FK `plan_id -> ledger_plans(id) ON DELETE SET NULL`, FK `owner_id -> users(id)`, retains `source VARCHAR(100)` |
| `ledger_events` | PK `id`, FK `owner_id -> users(id)` |
| `equipment_devices` | PK `id`, UK `code`, FK `category_id`, FK `location_id`, `status` (`available`/`borrowed`/`repairing`/`retired`) |
| `equipment_borrows` | PK `id`, FK `device_id`, `applicant_id -> users`, `department_id -> departments`, `approver_id -> users`, `condition_in`, `status` (`pending`/approved states) |
| `equipment_repairs` | PK `id`, FK `device_id`, `reporter_id -> users`, `status` (`pending`/resolved) |

## 5. REST API Contract Table (`/api/v1`)

Auth default: authenticated session required unless marked `public`.

| Domain | Method & Path | Role Restriction |
| --- | --- | --- |
| Health | `GET /api/v1/health` | `public` |
| Auth | `POST /api/v1/auth/login` | `public` (IP rate-limited) |
| Auth | `POST /api/v1/auth/logout` | `public` |
| Auth | `GET /api/v1/auth/me` | authenticated |
| Auth | `PUT /api/v1/auth/me/password` | authenticated |
| Ledger | `GET/POST /api/v1/ledger/articles`, `PUT/DELETE /{id}`, `POST /bulk-delete`, `POST /import` | authenticated (service checks ownership for non-admin) |
| Ledger | `GET/POST /api/v1/ledger/plans`, `PUT/DELETE /{id}`, `POST /bulk-delete`, `POST/DELETE /{id}/link`, `POST /import` | authenticated (ownership checked) |
| Ledger | `GET/POST /api/v1/ledger/events`, `PUT/DELETE /{id}`, `POST /import` | authenticated (ownership checked) |
| Ledger | `GET /api/v1/ledger/meta`, `GET /api/v1/ledger/stats` | authenticated |
| Equipment | `GET /api/v1/equipment/dashboard` | authenticated |
| Equipment | `GET /api/v1/equipment/devices`, `GET /options`, `GET /status-counts`, `GET /{id}` | authenticated |
| Equipment | `POST/PUT/DELETE /api/v1/equipment/devices[/{id}]`, `POST /{id}/retire`, `POST /import` | `admin`, `manager` |
| Equipment | `GET /api/v1/equipment/borrows`, `GET /mine`, `GET /overdue`, `POST /`, `POST /{id}/return`, `POST /{id}/cancel` | authenticated |
| Equipment | `POST /api/v1/equipment/borrows/{id}/approve`, `POST /{id}/reject` | `admin`, `manager` |
| Equipment | `GET/POST /api/v1/equipment/repairs` | authenticated |
| Equipment | `POST /api/v1/equipment/repairs/{id}/resolve` | `admin`, `manager` |
| Equipment | `DELETE /api/v1/equipment/repairs/{id}` | `admin` |
| System | `GET /api/v1/system/users`, `POST`, `PUT /{id}`, `POST /{id}/reset-password`, `DELETE /{id}` | `admin` |
| System | `GET /api/v1/system/dicts/{type}` | authenticated |
| System | `POST /api/v1/system/dicts/{type}`, `PUT /{id}`, `DELETE /{id}` | `admin` |
| System | `GET /api/v1/system/logs` | `admin`, `manager` (manager scoped to equipment module in service) |

## 6. Verification Commands

```bash
# Frontend strict check + MPA build
cd frontend && npm run typecheck && npm run lint && npm run build

# Backend integration tests (uses Maven Wrapper; requires JDK 17+)
cd backend && ./mvnw -B test        # Windows: .\mvnw.cmd -B test

# Single fat JAR preview build (embeds frontend/dist/* + H2 dev profile)
cp -r frontend/dist/* backend/src/main/resources/static/
cd backend && ./mvnw -B -Pdev -DskipTests package
java -jar target/hdqn-platform.jar --spring.profiles.active=dev

# Production Ubuntu 22.04 full-stack verification
bash deploy/scripts/verify-ubuntu.sh
```

## 7. Known Pitfalls

- **Windows JAR lock**: Stop any running `java -jar backend/target/hdqn-platform.jar` process before running `mvnw.cmd package`.
- **Git executable bit**: Keep `backend/mvnw` mode `100755` (`git update-index --chmod=+x backend/mvnw`) when committing from Windows.
- **Nginx `alias` vs `try_files`**: Never reintroduce `alias` inside `location /app/`; root is `/usr/share/nginx/html` so `try_files $uri $uri/ /app/index.html;` works directly.
- **Portal HTML asset check**: After changing `frontend/src/portal/*` or `vite.config.ts`, inspect `frontend/dist/index.html` to confirm no `antd`/`react`/`echarts`/`xlsx` scripts leaked in.
- **Future dynamic portal**: Add public read-only APIs under `/api/v1/public/**` (exclude in `WebConfig.addInterceptors`) and fetch from `src/portal/main.ts` (reusing `src/api/http.ts`) or a lightweight AntD-free React mount inside `src/portal/`.
