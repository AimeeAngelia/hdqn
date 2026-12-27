package cn.edu.henu.hdqn.system.settings;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class PlatformSettingsRepository {

  private final JdbcTemplate jdbc;

  public PlatformSettingsRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Map<String, String> findAll() {
    Map<String, String> result = new LinkedHashMap<>();
    jdbc.query("SELECT setting_key, setting_value FROM platform_settings", rs -> {
      result.put(rs.getString("setting_key"), rs.getString("setting_value"));
    });
    return result;
  }

  public Optional<String> find(String key) {
    List<String> list = jdbc.query(
        "SELECT setting_value FROM platform_settings WHERE setting_key = ?",
        (rs, rowNum) -> rs.getString("setting_value"),
        key);
    return list.isEmpty() ? Optional.empty() : Optional.ofNullable(list.get(0));
  }

  public void upsert(String key, String value, LocalDateTime now) {
    Timestamp ts = Timestamp.valueOf(now);
    int updated = jdbc.update(
        "UPDATE platform_settings SET setting_value = ?, updated_at = ? WHERE setting_key = ?",
        value, ts, key);
    if (updated == 0) {
      jdbc.update(
          "INSERT INTO platform_settings (setting_key, setting_value, updated_at) VALUES (?, ?, ?)",
          key, value, ts);
    }
  }
}
