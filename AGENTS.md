# AGENTS.md — HDQN Platform

Guidance for AI coding agents working in `henu youth` (`hdqn-platform`).

## Read First
- Full structured architecture & API/DB map: [docs/AI_CONTEXT.md](docs/AI_CONTEXT.md)
- Human-readable comprehensive guide: [docs/PROJECT_GUIDE.md](docs/PROJECT_GUIDE.md)
- Ubuntu 22.04 deployment guide: [docs/DEPLOY_UBUNTU_2204.md](docs/DEPLOY_UBUNTU_2204.md)

## Non-Negotiable Rules
1. Backend root package is **`cn.edu.henu.hdqn`**. Zero legacy compatibility code (no SCrypt, no `SNAKE_CASE`, no `archive/`).
2. All API responses use strongly-typed Java `record` DTOs inside `ApiResponse<T>` / `PageResponse<T>` in pure `camelCase`. No `Map<String, Object>` responses.
3. SQL must remain dialect-neutral (MySQL 8.0 + H2 MySQL mode). Always use `new String[]{"id"}` for `PreparedStatement` generated keys.
4. Keep `ledger_articles.plan_id` unidirectional (`UNIQUE`, `ON DELETE SET NULL`). Do not add `article_id` to `ledger_plans` or `borrower_name`/`condition_out` to `equipment_borrows`.
5. **Multi-system RBAC**: use `@RequireSystem("<system>", roles = {...})` (never global single-role `@RequireRole`). Respect `users.is_super_admin` + `user_system_roles`, scoped users (`bind`/`unbind`/shared protection), scoped dicts (`departments` global, `planCategories` ledger, `categories`/`locations` equipment, `committeeUnits`/`colleges` weekly), and `audit_logs.system_code`.
6. Never mutate `V1__init_schema.sql` once deployed in production; add a new Flyway migration version.
7. Frontend is a **Vite MPA** (`base: '/'`):
   - `frontend/index.html` (`/`) → `src/portal/main.ts` — MUST stay free of `react`, `antd`, `echarts`, and `xlsx`.
   - `frontend/app/index.html` (`/app/`) → `src/main.tsx` — Unified login entry routing users into `admin` / `ledger` / `equipment` / `weekly` views.
8. **DO NOT modify, shorten, or disable** the ~3.9s portal intro animation.
9. Register workspace routes ONLY in `frontend/src/router/routes.tsx` (`APP_ROUTES`, lazy imports) and systems in `frontend/src/router/systems.ts`.
10. Keep H2 runtime dependency isolated to Maven profile `-Pdev`, and keep `backend/mvnw` and `deploy/scripts/*.sh` LF-terminated with Git mode `100755`.

## Standard Commands
- Frontend verify & build: `cd frontend && npm run typecheck && npm run lint && npm run build`
- Backend tests: `cd backend && ./mvnw -B test` (Windows: `.\mvnw.cmd -B test`)
- Single-JAR bundle: `bash tools/build-all.sh` (Windows: `pwsh tools/build-all.ps1`)
- Ubuntu interactive deploy: `bash deploy/scripts/deploy-ubuntu.sh`
