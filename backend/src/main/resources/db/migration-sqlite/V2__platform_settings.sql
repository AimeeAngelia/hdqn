CREATE TABLE IF NOT EXISTS platform_settings (
  setting_key   TEXT NOT NULL PRIMARY KEY,
  setting_value TEXT NULL,
  updated_at    TEXT NOT NULL
);
