# HDQN 综合管理平台 · 详细讲解文档（人类阅读版）

欢迎来到 **河南大学青年融媒体中心综合管理平台（HDQN Platform）**。本平台采用 **「统一门户 + 统一登录分流 + 多子系统严格隔离 + 分级系统治理」** 架构，服务于河南大学青年融媒体中心的日常内容生产、器材资产管理和平台统筹治理。

> 如果你是用 AI 编程助手协作开发，请让它先读取根目录的 [AGENTS.md](../AGENTS.md) 和机器友好版上下文文档 [docs/AI_CONTEXT.md](./AI_CONTEXT.md)。

---

## 1. 整体定位与登录分流体验

平台对外由两大部分组成：
1. **公开门户首页（`/`）**：面向全校师生与招新访客的品牌展示站（保留 3.9s 开屏动画与零 AntD 隔离），右上角「工作平台」跳转至统一入口 `/app/`。
2. **统一登录与多子系统工作台（`/app/`）**：一套登录页，登录后**根据账号权限自动分流**：
   - **单系统成员 / 单系统管理员**（例如只属于「工作台账」或只属于「设备管家」）：登录后直接进入自己所属的子系统，侧边栏**完全看不到其他子系统**；若手动输入其他系统的地址或直接调用接口，前后端均会返回 `403 无权访问`。
   - **多系统兼职人员 / 总系统管理员**：侧边栏顶部自动出现**「切换系统」下拉按钮**，可在自己有权进入的多个系统（如 `平台总控台` / `工作台账` / `设备管家`）间一键切换，每个系统视图独立聚焦。

```mermaid
flowchart LR
  User["浏览器访客 / 成员 / 管理员"] --> Nginx["Nginx 1.27"]
  Nginx -->|"/"| Portal["公开门户<br/>(零 React / AntD)"]
  Nginx -->|"/app/"| Login["统一登录入口"]
  Login -->|"仅归属 ledger"| Ledger["工作台账工作台<br/>(/app/ledger/*)"]
  Login -->|"仅归属 equipment"| Equip["设备管家工作台<br/>(/app/equipment/*)"]
  Login -->|"仅归属 weekly"| Weekly["团团周历工作台<br/>(/app/weekly/*)"]
  Login -->|"总系统管理员 (isSuperAdmin)"| Admin["平台总控台<br/>(/app/admin/*) + 系统切换器"]
  Ledger --> API["Spring Boot 3.5<br/>(@RequireSystem + 细粒度校验)"]
  Equip --> API
  Weekly --> API
  Admin --> API
  API --> DB[("MySQL 8.0 (19 张范式化表)")]
```

---

## 2. 分级治理模型（总系统管理员 vs 子系统管理员）

采用 **「全局身份 + 分系统授权」** 模型（`users.is_super_admin` + `user_system_roles`）：

### 2.1 人员与账号管理

| 能力 | 子系统管理员（绑定某系统 `admin`） | 总系统管理员（`isSuperAdmin`） |
| --- | --- | --- |
| **可见范围** | 仅可见已绑定本系统的非总管人员及本系统角色 | 可见全平台全部人员及所有子系统权限 |
| **新建账号** | 新建专属账号并自动绑定到本系统 | 新建任意账号，可设总管或同时分配多个系统角色 |
| **添加已有人员** | 输入精确用户名即可把已有人员加入本系统（不泄露全站名单） | 直接在编辑表单勾选任意子系统权限 |
| **编辑 / 重置密码 / 停用 / 删除** | 纯本系统账号：全权操作；<br>**跨系统共享账号**：仅可调整本系统角色或「移出本系统」（防误伤其他部门）；<br>总管账号：禁止任何操作 | 全平台任意账号全权管理（保护至少保留 1 名启用总管） |

### 2.2 基础字典分级管理

| 字典类型 | 归属域 | 只读使用 | 增删改权限 |
| --- | --- | --- | --- |
| **中心部门 (`departments`)** | `global`（公共） | 所有已登录账号 | **仅总系统管理员**（子系统内只读提示） |
| **计划分类 (`planCategories`)** | `ledger` | 工作台账、总控台 | **台账管理员** + 总系统管理员 |
| **设备分类 (`categories`)** | `equipment` | 设备管家、总控台 | **设备管理员** + 总系统管理员 |
| **存放位置 (`locations`)** | `equipment` | 设备管家、总控台 | **设备管理员** + 总系统管理员 |
| **校团委部门 (`committeeUnits`)** | `weekly` | 团团周历、总控台 | **周历管理员** + 总系统管理员 |
| **学院（部） (`colleges`)** | `weekly` | 团团周历、总控台 | **周历管理员** + 总系统管理员 |

### 2.3 审计日志分级隔离

每条日志均带有 `system_code` 字段：
- **工作台账审计日志**（台账管理员可见）：仅 `ledger`；
- **设备管家审计日志**（设备管理员、设备库管可见）：仅 `equipment`；
- **全站审计日志**（总系统管理员可见）：全平台全部日志，支持按「所属系统 + 模块 + 操作人 + 日期 + 关键词」联动检索。

---

## 3. 各小系统内角色与精细权限矩阵

> 前端精准控制按钮显隐，后端通过 `@RequireSystem` 与 Service 层做双重硬校验。

### 3.1 工作台账系统（`ledger`）

| 能力 | 台账成员 (`member`) | 台账管理员 (`admin`) / 总管 |
| --- | :---: | :---: |
| 工作概览、推文/计划/活动全部列表浏览与导出 | ✅ | ✅ |
| 新增推文 / 工作计划 / 大型活动 / Excel 导入（归属本人） | ✅ | ✅ |
| 编辑 / 删除 / 批量删除推文、计划、活动 | **仅自己录入的记录** | ✅ 全部记录 |
| 计划与推文关联 / 解绑 | **仅自己的计划与推文** | ✅ 全部 |
| 台账人员管理 / 计划分类字典 / 台账审计日志 | ❌（403） | ✅ |

### 3.2 设备管家系统（`equipment`）

| 能力 | 设备成员 (`member`) | 设备库管 (`manager`) | 设备管理员 (`admin`) / 总管 |
| --- | :---: | :---: | :---: |
| 设备概览、设备台账与详情浏览 | ✅ | ✅ | ✅ |
| 设备录入 / 编辑 / 报废 / 删除 / 导入 | ❌（403） | ✅ | ✅ |
| 借还中心：查看列表与逾期清单 | **仅本人记录** | ✅ 全部 | ✅ 全部 |
| 借还中心：申请借出 | ✅（待审批） | ✅（免审生效） | ✅（免审生效） |
| 借还中心：审批 / 驳回 | ❌（403） | ✅ | ✅ |
| 借还中心：归还 / 撤回 | **仅本人记录** | ✅ 全部 | ✅ 全部 |
| 报修管理：查看列表 | **仅本人报修** | ✅ 全部 | ✅ 全部 |
| 报修管理：提交报修 | ✅ | ✅ | ✅ |
| 报修管理：完结维修（`resolve`） | ❌（403） | ✅ | ✅ |
| 报修管理：删除工单 | ❌（403） | ❌（403） | ✅ |
| 设备审计日志 | ❌（403） | ✅ | ✅ |
| 设备人员管理 / 设备分类与存放位置字典 | ❌（403） | ❌（403） | ✅ |

### 3.3 团团周历系统（`weekly`）

替代原有校级部门与院级学院两份 Excel 收集表，采用 **自主申报模式**（无固定任务/未报催报考核），支持 **100% 结构化拆解填报、海报/二维码上传、审核流转与复杂多条件 Excel 导出**。

| 能力 | 校级部门填报员 (`dept_reporter`) | 院级学院填报员 (`college_reporter`) | 活动审核员 (`editor`) | 周历管理员 (`admin`) / 总管 |
| --- | :---: | :---: | :---: | :---: |
| 登录后默认入口 | 直达活动填报页 | 直达活动填报页 | 周历概览 | 周历概览 |
| 自主申报/修改/删除本人未通过活动 | 仅校级 (`school`) | 仅院级 (`college`) | ✅ 全部 | ✅ 全部 |
| 查看其他单位活动与联系人 | ❌（后端隔离） | ❌（后端隔离） | ✅ 全部 | ✅ 全部 |
| 审核通过 / 驳回 / 排序 / 导入 Excel | ❌（403） | ❌（403） | ✅ | ✅ |
| 多条件筛选、字段自选与分页签 Excel 导出 | 仅本人申报 | 仅本人申报 | ✅ 全部 | ✅ 全部 |
| 期次编辑与状态切换 | ❌（403） | ❌（403） | ✅ | ✅ |
| 新建 / 删除期次 | ❌（403） | ❌（403） | ❌（403） | ✅ |
| 周历审计日志 | ❌（403） | ❌（403） | ✅ | ✅ |
| 周历人员管理 / 部门与学院字典 | ❌（403） | ❌（403） | ❌（403） | ✅ |

---

## 3.4 外观主题（全浅色 / 深色 / 跟随系统）

门户（`/`）、统一登录页（`/app/`）、首次初始化向导与工作台共享 `localStorage['hdqn_theme']`（支持 `浅色` / `深色` / `跟随系统` 三态切换），首屏 `<head>` 同步脚本注入 `data-theme` 与 `colorScheme` 防止闪烁，并联动 Ant Design 5 算法与 ECharts 主题。
- **浅色模式**：全亮白美观风格（纯白侧边栏与移动端抽屉、柔和蓝选中态、浅灰代码块与清爽边框）；
- **深色模式**：深邃暗蓝夜间风格。
- 门户开屏动画（~3.9s）保持原样不受影响。

## 3.5 首次运行网页初始化向导与总控台运维

- 生产安装器设置 `APP_AUTO_CREATE_ADMIN=false`；首次空库打开 `/app/` 自动进入 **3 步初始化向导**（管理员账号 → 站点名称与默认外观 → 子系统启用、字典/首期周历与安全参数）。
- 总系统管理员可在 `/app/admin/settings`（**系统设置与运维**）管理站点信息、启停子系统、测试与切换/迁移数据库、创建/下载/上传恢复 `.zip` 全量备份及触发优雅重启。

---

## 4. 数据库 19 表范式结构（Flyway V1）

所有建表语句位于 [V1__init_schema.sql](../backend/src/main/resources/db/migration/V1__init_schema.sql)：
- **平台治理域（3 张）**：`systems`（子系统注册表）、`users`（`is_super_admin`、可选 `default_unit_type`/`default_unit_id`）、`user_system_roles`（`(user_id, system_code)` 唯一约束）。
- **分级字典域（6 张）**：`departments`、`plan_categories`、`equipment_categories`、`equipment_locations`、`weekly_committee_units`、`weekly_colleges`。
- **审计域（1 张）**：`audit_logs`（含 `system_code` 与索引）。
- **工作台账域（3 张）**：`ledger_plans`、`ledger_articles`（单向外键 `plan_id UNIQUE ON DELETE SET NULL`）、`ledger_events`。
- **设备管家域（3 张）**：`equipment_devices`、`equipment_borrows`（无冗余 `borrower_name`，统一 `JOIN users`）、`equipment_repairs`。
- **团团周历域（3 张）**：`weekly_issues`、`weekly_files`、`weekly_activities`。

---

## 5. 极简部署与本地开发

### 5.1 Ubuntu 22.04 生产交互式部署（免手配 `.env`）

```bash
bash deploy/scripts/deploy-ubuntu.sh
```

向导会自动生成内网数据库密码与 `APP_SECRET`，仅交互式确认 **访问端口、总管初始口令（可回车随机生成）、HTTPS Cookie 策略、JVM 内存档位** 4 项并附带中文解释。详见 [docs/DEPLOY_UBUNTU_2204.md](./DEPLOY_UBUNTU_2204.md)。

### 5.2 本地免 MySQL 快速预览

```bash
# 1. 构建统一前端（含门户 + 工作台 Vite MPA）
cd frontend && npm ci && npm run build
# 2. 同步静态产物并打包 -Pdev（内置 H2 内存数据库与 Maven Wrapper）
cp -r dist/* ../backend/src/main/resources/static/
cd ../backend && ./mvnw -B -Pdev -DskipTests package
java -jar target/hdqn-platform.jar --spring.profiles.active=dev
```
访问 `http://127.0.0.1:8080/`（门户）或 `http://127.0.0.1:8080/app/`（总管默认账号 `admin` / `HdqnAdmin2026`）。

---

## 6. 未来如何接入新的业务子系统？

1. 在 `backend/.../security/SystemRegistry.java` 注册新系统常量与合法角色集，并在 `InitialAdminRunner` 中 `catalog.ensureSystem(...)` 写入 `systems` 表；
2. 新增 Flyway 迁移（`V2__add_<system>.sql`）创建业务表，控制器类级标注 `@RequireSystem("<code_name>")`；
3. 在前端 `frontend/src/router/systems.ts` 的 `SYSTEM_META` 与 `frontend/src/router/routes.tsx` 的 `APP_ROUTES` 注册页面路由。

无需改动登录页、会话机制、人员管理框架或审计日志框架。
