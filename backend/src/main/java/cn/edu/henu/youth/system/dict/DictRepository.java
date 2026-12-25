package cn.edu.henu.youth.system.dict;

import cn.edu.henu.youth.common.ApiException;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * 基础字典仓储：严格白名单校验表名（departments / equipment_categories / equipment_locations）。
 */
@Repository
public class DictRepository {

  public record DictItem(long id, String name, LocalDateTime createdAt) {
  }

  private static final Map<String, String> TABLES = Map.of(
      "departments", "departments",
      "categories", "equipment_categories",
      "locations", "equipment_locations");

  private static final Map<String, String> LABELS = Map.of(
      "departments", "部门",
      "categories", "设备分类",
      "locations", "存放位置");

  private final JdbcTemplate jdbc;

  public DictRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public String resolveTable(String type) {
    String table = type == null ? null : TABLES.get(type.trim().toLowerCase());
    if (table == null) {
      throw ApiException.notFound("不支持的字典类型");
    }
    return table;
  }

  public String labelOf(String type) {
    return LABELS.getOrDefault(type.trim().toLowerCase(), "字典项");
  }

  public List<DictItem> list(String type) {
    String table = resolveTable(type);
    return jdbc.query("SELECT id, name, created_at FROM " + table + " ORDER BY id ASC",
        (rs, rowNum) -> {
          Timestamp created = rs.getTimestamp("created_at");
          return new DictItem(rs.getLong("id"), rs.getString("name"),
              created == null ? null : created.toLocalDateTime());
        });
  }

  public DictItem findById(String type, long id) {
    String table = resolveTable(type);
    List<DictItem> rows = jdbc.query("SELECT id, name, created_at FROM " + table + " WHERE id = ?",
        (rs, rowNum) -> {
          Timestamp created = rs.getTimestamp("created_at");
          return new DictItem(rs.getLong("id"), rs.getString("name"),
              created == null ? null : created.toLocalDateTime());
        }, id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public Long findIdByName(String type, String name) {
    String table = resolveTable(type);
    List<Long> ids = jdbc.queryForList("SELECT id FROM " + table + " WHERE name = ?", Long.class, name);
    return ids.isEmpty() ? null : ids.get(0);
  }

  public long count(String type) {
    String table = resolveTable(type);
    Long total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    return total == null ? 0 : total;
  }

  public long insert(String type, String name, LocalDateTime now) {
    String table = resolveTable(type);
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement(
          "INSERT INTO " + table + " (name, created_at) VALUES (?, ?)",
          Statement.RETURN_GENERATED_KEYS);
      ps.setString(1, name);
      ps.setTimestamp(2, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public void rename(String type, long id, String name) {
    String table = resolveTable(type);
    jdbc.update("UPDATE " + table + " SET name = ? WHERE id = ?", name, id);
  }

  public void delete(String type, long id) {
    String table = resolveTable(type);
    jdbc.update("DELETE FROM " + table + " WHERE id = ?", id);
  }
}
