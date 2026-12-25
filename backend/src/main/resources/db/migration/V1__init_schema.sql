-- ============================================================================
-- 河大青年融媒体中心综合管理平台（HENU Youth Platform）
-- Flyway V1 初始表结构（兼容 MySQL 8.0 InnoDB utf8mb4 及 H2 MySQL 测试模式）
-- 注：MySQL 生产库在 deploy/mysql/init.sql 中统一指定 utf8mb4 / utf8mb4_0900_ai_ci
-- ============================================================================

-- 1. 基础字典表
CREATE TABLE IF NOT EXISTS departments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT uk_departments_name UNIQUE (name)
);

CREATE TABLE IF NOT EXISTS equipment_categories (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT uk_equipment_categories_name UNIQUE (name)
);

CREATE TABLE IF NOT EXISTS equipment_locations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(64) NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT uk_equipment_locations_name UNIQUE (name)
);

-- 2. 统一用户表（admin / manager / user）
CREATE TABLE IF NOT EXISTS users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(64) NOT NULL,
  display_name VARCHAR(64) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  role VARCHAR(16) NOT NULL DEFAULT 'user',
  department_id BIGINT NULL,
  phone VARCHAR(32) NULL,
  active TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT uk_users_username UNIQUE (username),
  CONSTRAINT fk_users_department FOREIGN KEY (department_id) REFERENCES departments (id)
);

CREATE INDEX idx_users_role_active ON users (role, active);
CREATE INDEX idx_users_department ON users (department_id);

-- 3. 统一审计日志表（覆盖 auth / ledger / equipment / system）
CREATE TABLE IF NOT EXISTS audit_logs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  module VARCHAR(24) NOT NULL,
  user_id BIGINT NULL,
  username VARCHAR(64) NOT NULL,
  display_name VARCHAR(64) NULL,
  role VARCHAR(16) NULL,
  action VARCHAR(64) NOT NULL,
  entity VARCHAR(32) NULL,
  entity_id BIGINT NULL,
  summary VARCHAR(500) NOT NULL,
  detail MEDIUMTEXT NULL,
  ip VARCHAR(64) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
);

CREATE INDEX idx_audit_created_at ON audit_logs (created_at);
CREATE INDEX idx_audit_module ON audit_logs (module);
CREATE INDEX idx_audit_entity ON audit_logs (entity, entity_id);
CREATE INDEX idx_audit_user ON audit_logs (username);
CREATE INDEX idx_audit_action ON audit_logs (action);

-- 4. 工作台账域：推文台账 / 发布计划 / 大型活动
CREATE TABLE IF NOT EXISTS ledger_articles (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(200) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'draft',
  url VARCHAR(500) NULL,
  publisher VARCHAR(200) NULL,
  typesetter VARCHAR(200) NULL,
  copywriter VARCHAR(200) NULL,
  photographer VARCHAR(200) NULL,
  source VARCHAR(100) NULL,
  publish_date DATE NULL,
  plan_id BIGINT NULL,
  remark VARCHAR(1000) NULL,
  owner_id BIGINT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_ledger_articles_owner FOREIGN KEY (owner_id) REFERENCES users (id)
);

CREATE INDEX idx_ledger_articles_status ON ledger_articles (status);
CREATE INDEX idx_ledger_articles_publish_date ON ledger_articles (publish_date);
CREATE INDEX idx_ledger_articles_owner ON ledger_articles (owner_id);
CREATE INDEX idx_ledger_articles_plan ON ledger_articles (plan_id);

CREATE TABLE IF NOT EXISTS ledger_plans (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  planned_date DATE NOT NULL,
  title VARCHAR(200) NOT NULL,
  planned_typesetter VARCHAR(50) NULL,
  category VARCHAR(50) NULL,
  remark VARCHAR(1000) NULL,
  article_id BIGINT NULL,
  source VARCHAR(16) NOT NULL DEFAULT 'manual',
  owner_id BIGINT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_ledger_plans_owner FOREIGN KEY (owner_id) REFERENCES users (id)
);

CREATE INDEX idx_ledger_plans_date ON ledger_plans (planned_date);
CREATE INDEX idx_ledger_plans_article ON ledger_plans (article_id);
CREATE INDEX idx_ledger_plans_owner ON ledger_plans (owner_id);

CREATE TABLE IF NOT EXISTS ledger_events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  event_date DATE NOT NULL,
  location VARCHAR(200) NULL,
  chief VARCHAR(50) NULL,
  host_camera VARCHAR(50) NULL,
  side_camera VARCHAR(50) NULL,
  copywriter VARCHAR(50) NULL,
  typesetter VARCHAR(50) NULL,
  editor VARCHAR(50) NULL,
  duty VARCHAR(50) NULL,
  remark VARCHAR(1000) NULL,
  source VARCHAR(16) NOT NULL DEFAULT 'manual',
  owner_id BIGINT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_ledger_events_owner FOREIGN KEY (owner_id) REFERENCES users (id)
);

CREATE INDEX idx_ledger_events_date ON ledger_events (event_date);
CREATE INDEX idx_ledger_events_owner ON ledger_events (owner_id);

-- 5. 设备管家域：设备台账 / 借还记录 / 维修工单
CREATE TABLE IF NOT EXISTS equipment_devices (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(160) NOT NULL,
  model VARCHAR(120) NULL,
  spec VARCHAR(255) NULL,
  category_id BIGINT NULL,
  location_id BIGINT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'available',
  owner VARCHAR(64) NULL,
  purchase_date DATE NULL,
  price DECIMAL(12, 2) NULL,
  supplier VARCHAR(120) NULL,
  note VARCHAR(500) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT uk_equipment_devices_code UNIQUE (code),
  CONSTRAINT fk_equipment_devices_category FOREIGN KEY (category_id) REFERENCES equipment_categories (id),
  CONSTRAINT fk_equipment_devices_location FOREIGN KEY (location_id) REFERENCES equipment_locations (id)
);

CREATE INDEX idx_equipment_devices_status ON equipment_devices (status);
CREATE INDEX idx_equipment_devices_category ON equipment_devices (category_id);
CREATE INDEX idx_equipment_devices_location ON equipment_devices (location_id);

CREATE TABLE IF NOT EXISTS equipment_borrows (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  device_id BIGINT NOT NULL,
  applicant_id BIGINT NOT NULL,
  borrower_name VARCHAR(64) NOT NULL,
  department_id BIGINT NULL,
  purpose VARCHAR(255) NULL,
  borrow_date DATE NULL,
  expected_return_date DATE NOT NULL,
  actual_return_date DATE NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'pending',
  approver_id BIGINT NULL,
  condition_out VARCHAR(20) NULL,
  condition_in VARCHAR(20) NULL,
  note VARCHAR(500) NULL,
  reject_reason VARCHAR(255) NULL,
  return_note VARCHAR(500) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  CONSTRAINT fk_equipment_borrows_device FOREIGN KEY (device_id) REFERENCES equipment_devices (id),
  CONSTRAINT fk_equipment_borrows_applicant FOREIGN KEY (applicant_id) REFERENCES users (id),
  CONSTRAINT fk_equipment_borrows_department FOREIGN KEY (department_id) REFERENCES departments (id),
  CONSTRAINT fk_equipment_borrows_approver FOREIGN KEY (approver_id) REFERENCES users (id)
);

CREATE INDEX idx_equipment_borrows_device ON equipment_borrows (device_id);
CREATE INDEX idx_equipment_borrows_applicant ON equipment_borrows (applicant_id);
CREATE INDEX idx_equipment_borrows_status ON equipment_borrows (status);
CREATE INDEX idx_equipment_borrows_expected_return ON equipment_borrows (expected_return_date);

CREATE TABLE IF NOT EXISTS equipment_repairs (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  device_id BIGINT NOT NULL,
  reporter_id BIGINT NOT NULL,
  description VARCHAR(500) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'pending',
  result VARCHAR(500) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  resolved_at DATETIME(3) NULL,
  CONSTRAINT fk_equipment_repairs_device FOREIGN KEY (device_id) REFERENCES equipment_devices (id),
  CONSTRAINT fk_equipment_repairs_reporter FOREIGN KEY (reporter_id) REFERENCES users (id)
);

CREATE INDEX idx_equipment_repairs_device ON equipment_repairs (device_id);
CREATE INDEX idx_equipment_repairs_reporter ON equipment_repairs (reporter_id);
CREATE INDEX idx_equipment_repairs_status ON equipment_repairs (status);
