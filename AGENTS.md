# AGENTS.md — HDQN Platform

Guidance for AI coding agents working in `henu youth` (`hdqn-platform`).

## Read First
- Full structured architecture & API/DB map: [docs/AI_CONTEXT.md](docs/AI_CONTEXT.md)
- Human-readable comprehensive guide: [docs/PROJECT_GUIDE.md](docs/PROJECT_GUIDE.md)
- Ubuntu 22.04 deployment guide: [docs/DEPLOY_UBUNTU_2204.md](docs/DEPLOY_UBUNTU_2204.md)

## Non-Negotiable Rules
1. Backend root package is **`cn.edu.henu.hdqn`**. Zero legacy compatibility code (no SCrypt, no `SNAKE_CASE`, no `archive/`, no `/portal` redirects).
2. All API responses use strongly-typed Java `record` DTOs inside `ApiResponse<T>` / `PageResponse<T>` in pure `camelCase`. No `Map<String, Object>` responses.
3. SQL must remain dialect-neutral (compatible with MySQL 8.0 and H2 MySQL mode). Always use `new String[]{"id"}` for `PreparedStatement` generated keys.
4. Keep `ledger_articles.plan_id` unidirectional (`UNIQUE`, `ON DELETE SET NULL`). Do not add `article_id` to `ledger_plans`, or `borrower_name`/`condition_out` to `equipment_borrows`.
5. Never mutate `V1__init_schema.sql`; add a new Flyway migration version.
6. Frontend is a **Vite MPA** (`base: '/'`):
   - `frontend/index.html` (`/`) → `src/portal/main.ts` — MUST stay free of `react`, `antd`, `echarts`, and `xlsx`.
   - `frontend/app/index.html` (`/app/`) → `src/main.tsx` — AntD 5 + lazy-loaded workspace routes.
7. **DO NOT modify, shorten, or disable** the ~3.9s portal intro animation in `frontend/index.html` / `src/portal/portal.css` / `src/portal/main.ts`.
8. Register workspace routes ONLY in `frontend/src/router/routes.tsx` (`APP_ROUTES`, default-export lazy imports). Sidebar menu, selected key, and `<RequireRole>` derive from it.
9. Keep H2 runtime dependency isolated to Maven profile `-Pdev`.
10. Target production environment is **Ubuntu 22.04 LTS** (Docker Compose primary, systemd fallback).

## Standard Commands
- Frontend verify & build: `cd frontend && npm run typecheck && npm run lint && npm run build`
- Backend tests: `cd backend && ./mvnw -B test` (Windows: `.\mvnw.cmd -B test`)
- Single-JAR bundle: `bash tools/build-all.sh` (Windows: `pwsh tools/build-all.ps1`)
- Keep `backend/mvnw` executable (`100755`) in Git.
