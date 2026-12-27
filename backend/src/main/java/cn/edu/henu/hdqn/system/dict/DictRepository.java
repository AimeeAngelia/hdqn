package cn.edu.henu.hdqn.system.dict;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.security.SystemRegistry;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class DictRepository {

  public record DictItem(long id, String name, LocalDateTime createdAt) {
  }

  public record DictSpec(String table, String label, String ownerScope) {
  }

  public static final String SCOPE_GLOBAL = "global";

  private static final Map<String, DictSpec> SPECS = Map.of(
      "departments", new DictSpec("departments", "部门", SCOPE_GLOBAL),
      "plancategories", new DictSpec("plan_categories", "计划分类", SystemRegistry.LEDGER),
      "categories", new DictSpec("equipment_categories", "设备分类", SystemRegistry.EQUIPMENT),
      "locations", new DictSpec("equipment_locations", "存放位置", SystemRegistry.EQUIPMENT),
      "committeeunits", new DictSpec("weekly_committee_units", "校团委部门", SystemRegistry.WEEKLY),
      "colleges", new DictSpec("weekly_colleges", "学院（部）", SystemRegistry.WEEKLY));

  private final JdbcTemplate jdbc;

  public DictRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public DictSpec resolveSpec(String type) {
    DictSpec spec = type == null ? null : SPECS.get(type.trim().toLowerCase());
    if (spec == null) {
      throw ApiException.notFound("不支持的字典类型：" + type);
    }
    return spec;
  }

  public String resolveTable(String type) {
    return resolveSpec(type).table();
  }

  public String labelOf(String type) {
    return resolveSpec(type).label();
  }

  public String ownerScopeOf(String type) {
    return resolveSpec(type).ownerScope();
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
          new String[] {"id"});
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
