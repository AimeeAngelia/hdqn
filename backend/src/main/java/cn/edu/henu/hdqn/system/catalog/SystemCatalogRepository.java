package cn.edu.henu.hdqn.system.catalog;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SystemCatalogRepository {

  public record SystemInfoView(
      String code,
      String name,
      String description,
      int sortOrder,
      boolean enabled) {
  }

  private final JdbcTemplate jdbc;

  public SystemCatalogRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<SystemInfoView> listEnabled() {
    return jdbc.query("""
        SELECT code, name, description, sort_order, enabled
        FROM systems
        WHERE enabled = 1
        ORDER BY sort_order ASC, code ASC
        """,
        (rs, rowNum) -> new SystemInfoView(
            rs.getString("code"),
            rs.getString("name"),
            rs.getString("description"),
            rs.getInt("sort_order"),
            rs.getInt("enabled") == 1));
  }

  public boolean exists(String code) {
    Long count = jdbc.queryForObject("SELECT COUNT(*) FROM systems WHERE code = ?", Long.class, code);
    return count != null && count > 0;
  }

  public void ensureSystem(String code, String name, String description, int sortOrder, LocalDateTime now) {
    if (!exists(code)) {
      jdbc.update("""
          INSERT INTO systems (code, name, description, sort_order, enabled, created_at)
          VALUES (?, ?, ?, ?, 1, ?)
          """, code, name, description, sortOrder, Timestamp.valueOf(now));
    }
  }
}
