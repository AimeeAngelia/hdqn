CREATE TABLE IF NOT EXISTS platform_settings (
  setting_key   VARCHAR(64) NOT NULL,
  setting_value TEXT        NULL,
  updated_at    DATETIME    NOT NULL,
  PRIMARY KEY (setting_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
