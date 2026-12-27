-- ============================================================================
-- 河南大学青年融媒体中心综合管理平台（HDQN Platform）
-- Flyway V1 SQLite 表结构（20 张表之一：V1 含 19 张核心表，开启 WAL 与外键约束）
-- ============================================================================

CREATE TABLE IF NOT EXISTS systems (
  code TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  description TEXT NULL,
  sort_order INTEGER NOT NULL DEFAULT 0,
  enabled INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE TABLE IF NOT EXISTS departments (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE TABLE IF NOT EXISTS plan_categories (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE TABLE IF NOT EXISTS equipment_categories (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE TABLE IF NOT EXISTS equipment_locations (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE TABLE IF NOT EXISTS weekly_committee_units (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE TABLE IF NOT EXISTS weekly_colleges (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE TABLE IF NOT EXISTS users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  username TEXT NOT NULL UNIQUE,
  display_name TEXT NOT NULL,
  password_hash TEXT NOT NULL,
  is_super_admin INTEGER NOT NULL DEFAULT 0,
  department_id INTEGER NULL REFERENCES departments (id),
  default_unit_type TEXT NULL,
  default_unit_id INTEGER NULL,
  phone TEXT NULL,
  active INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_users_super_active ON users (is_super_admin, active);
CREATE INDEX IF NOT EXISTS idx_users_department ON users (department_id);

CREATE TABLE IF NOT EXISTS user_system_roles (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  system_code TEXT NOT NULL REFERENCES systems (code),
  role TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
  UNIQUE (user_id, system_code)
);

CREATE INDEX IF NOT EXISTS idx_usr_system_role ON user_system_roles (system_code, role);

CREATE TABLE IF NOT EXISTS audit_logs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  system_code TEXT NOT NULL DEFAULT 'admin',
  module TEXT NOT NULL,
  user_id INTEGER NULL,
  username TEXT NOT NULL,
  display_name TEXT NULL,
  role TEXT NULL,
  action TEXT NOT NULL,
  entity TEXT NULL,
  entity_id INTEGER NULL,
  summary TEXT NOT NULL,
  detail TEXT NULL,
  ip TEXT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_audit_created_at ON audit_logs (created_at);
CREATE INDEX IF NOT EXISTS idx_audit_system ON audit_logs (system_code);
CREATE INDEX IF NOT EXISTS idx_audit_module ON audit_logs (module);
CREATE INDEX IF NOT EXISTS idx_audit_entity ON audit_logs (entity, entity_id);
CREATE INDEX IF NOT EXISTS idx_audit_user ON audit_logs (username);
CREATE INDEX IF NOT EXISTS idx_audit_action ON audit_logs (action);

CREATE TABLE IF NOT EXISTS ledger_plans (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  planned_date TEXT NOT NULL,
  title TEXT NOT NULL,
  planned_typesetter TEXT NULL,
  category TEXT NULL,
  remark TEXT NULL,
  owner_id INTEGER NULL REFERENCES users (id),
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_ledger_plans_date ON ledger_plans (planned_date);
CREATE INDEX IF NOT EXISTS idx_ledger_plans_owner ON ledger_plans (owner_id);

CREATE TABLE IF NOT EXISTS ledger_articles (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  title TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'draft',
  url TEXT NULL,
  publisher TEXT NULL,
  typesetter TEXT NULL,
  copywriter TEXT NULL,
  photographer TEXT NULL,
  source TEXT NULL,
  publish_date TEXT NULL,
  plan_id INTEGER NULL UNIQUE REFERENCES ledger_plans (id) ON DELETE SET NULL,
  remark TEXT NULL,
  owner_id INTEGER NULL REFERENCES users (id),
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_ledger_articles_status ON ledger_articles (status);
CREATE INDEX IF NOT EXISTS idx_ledger_articles_publish_date ON ledger_articles (publish_date);
CREATE INDEX IF NOT EXISTS idx_ledger_articles_owner ON ledger_articles (owner_id);

CREATE TABLE IF NOT EXISTS ledger_events (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,
  event_date TEXT NOT NULL,
  location TEXT NULL,
  chief TEXT NULL,
  host_camera TEXT NULL,
  side_camera TEXT NULL,
  copywriter TEXT NULL,
  typesetter TEXT NULL,
  editor TEXT NULL,
  duty TEXT NULL,
  remark TEXT NULL,
  owner_id INTEGER NULL REFERENCES users (id),
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_ledger_events_date ON ledger_events (event_date);
CREATE INDEX IF NOT EXISTS idx_ledger_events_owner ON ledger_events (owner_id);

CREATE TABLE IF NOT EXISTS equipment_devices (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  code TEXT NOT NULL UNIQUE,
  name TEXT NOT NULL,
  model TEXT NULL,
  spec TEXT NULL,
  category_id INTEGER NULL REFERENCES equipment_categories (id),
  location_id INTEGER NULL REFERENCES equipment_locations (id),
  status TEXT NOT NULL DEFAULT 'available',
  owner TEXT NULL,
  purchase_date TEXT NULL,
  price REAL NULL,
  supplier TEXT NULL,
  note TEXT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_equipment_devices_status ON equipment_devices (status);
CREATE INDEX IF NOT EXISTS idx_equipment_devices_category ON equipment_devices (category_id);
CREATE INDEX IF NOT EXISTS idx_equipment_devices_location ON equipment_devices (location_id);

CREATE TABLE IF NOT EXISTS equipment_borrows (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  device_id INTEGER NOT NULL REFERENCES equipment_devices (id),
  applicant_id INTEGER NOT NULL REFERENCES users (id),
  department_id INTEGER NULL REFERENCES departments (id),
  purpose TEXT NULL,
  borrow_date TEXT NULL,
  expected_return_date TEXT NOT NULL,
  actual_return_date TEXT NULL,
  status TEXT NOT NULL DEFAULT 'pending',
  approver_id INTEGER NULL REFERENCES users (id),
  condition_in TEXT NULL,
  note TEXT NULL,
  reject_reason TEXT NULL,
  return_note TEXT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_equipment_borrows_device ON equipment_borrows (device_id);
CREATE INDEX IF NOT EXISTS idx_equipment_borrows_applicant ON equipment_borrows (applicant_id);
CREATE INDEX IF NOT EXISTS idx_equipment_borrows_status ON equipment_borrows (status);
CREATE INDEX IF NOT EXISTS idx_equipment_borrows_expected_return ON equipment_borrows (expected_return_date);

CREATE TABLE IF NOT EXISTS equipment_repairs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  device_id INTEGER NOT NULL REFERENCES equipment_devices (id),
  reporter_id INTEGER NOT NULL REFERENCES users (id),
  description TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending',
  result TEXT NULL,
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
  resolved_at TEXT NULL
);

CREATE INDEX IF NOT EXISTS idx_equipment_repairs_device ON equipment_repairs (device_id);
CREATE INDEX IF NOT EXISTS idx_equipment_repairs_reporter ON equipment_repairs (reporter_id);
CREATE INDEX IF NOT EXISTS idx_equipment_repairs_status ON equipment_repairs (status);

CREATE TABLE IF NOT EXISTS weekly_issues (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  week_label TEXT NOT NULL,
  date_range TEXT NOT NULL,
  title_preview TEXT NULL,
  status TEXT NOT NULL DEFAULT 'collecting',
  submit_deadline TEXT NULL,
  intro_text TEXT NULL,
  outro_red TEXT NULL,
  outro_dark TEXT NULL,
  end_word TEXT NOT NULL DEFAULT 'END',
  creator_id INTEGER NULL REFERENCES users (id),
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_weekly_issues_status ON weekly_issues (status);
CREATE INDEX IF NOT EXISTS idx_weekly_issues_created ON weekly_issues (created_at);

CREATE TABLE IF NOT EXISTS weekly_files (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  original_name TEXT NOT NULL,
  content_type TEXT NOT NULL,
  file_size INTEGER NOT NULL,
  storage_path TEXT NOT NULL,
  uploader_id INTEGER NOT NULL REFERENCES users (id),
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_weekly_files_uploader ON weekly_files (uploader_id);

CREATE TABLE IF NOT EXISTS weekly_activities (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  issue_id INTEGER NOT NULL REFERENCES weekly_issues (id) ON DELETE CASCADE,
  level TEXT NOT NULL,
  unit_id INTEGER NULL,
  unit_name TEXT NOT NULL,
  joint_units TEXT NULL,
  title TEXT NOT NULL,
  theme TEXT NOT NULL,
  activity_date TEXT NOT NULL,
  end_date TEXT NULL,
  start_time TEXT NOT NULL,
  end_time TEXT NULL,
  time_note TEXT NULL,
  campuses TEXT NOT NULL,
  location_detail TEXT NOT NULL,
  host_unit TEXT NOT NULL,
  organizer_unit TEXT NOT NULL,
  co_organizer_unit TEXT NULL,
  highlights TEXT NOT NULL,
  has_speaker INTEGER NOT NULL DEFAULT 0,
  speakers_json TEXT NULL,
  audience_tags TEXT NOT NULL,
  audience_detail TEXT NULL,
  signup_mode TEXT NOT NULL DEFAULT 'none',
  signup_channel TEXT NULL,
  signup_deadline TEXT NULL,
  signup_qr_file_id INTEGER NULL REFERENCES weekly_files (id) ON DELETE SET NULL,
  posters_json TEXT NULL,
  contact_name TEXT NOT NULL,
  contact_phone TEXT NOT NULL,
  extra_note TEXT NULL,
  status TEXT NOT NULL DEFAULT 'pending',
  review_comment TEXT NULL,
  reviewer_id INTEGER NULL REFERENCES users (id),
  reviewed_at TEXT NULL,
  sort_order INTEGER NOT NULL DEFAULT 0,
  owner_id INTEGER NOT NULL REFERENCES users (id),
  created_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime')),
  updated_at TEXT NOT NULL DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_weekly_act_issue ON weekly_activities (issue_id);
CREATE INDEX IF NOT EXISTS idx_weekly_act_level ON weekly_activities (level);
CREATE INDEX IF NOT EXISTS idx_weekly_act_status ON weekly_activities (status);
CREATE INDEX IF NOT EXISTS idx_weekly_act_owner ON weekly_activities (owner_id);
CREATE INDEX IF NOT EXISTS idx_weekly_act_date ON weekly_activities (activity_date);
