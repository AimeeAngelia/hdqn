package cn.edu.henu.hdqn.system.audit;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuditRepository {

  private static final String COLUMNS =
      "id, system_code, module, user_id, username, display_name, role, action, entity, entity_id, summary, detail, ip, created_at";

  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;

  public AuditRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
    this.jdbc = jdbc;
    this.mapper = mapper;
  }

  public void insert(String systemCode, String module, Long userId, String username, String displayName, String role,
      String action, String entity, Long entityId, String summary, String detailJson, String ip, LocalDateTime now) {
    jdbc.update("""
        INSERT INTO audit_logs
          (system_code, module, user_id, username, display_name, role, action, entity, entity_id, summary, detail, ip, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, systemCode, module, userId, username, displayName, role, action, entity, entityId, summary, detailJson,
        ip, Timestamp.valueOf(now));
  }

  public record QueryFilter(
      String systemCode,
      String module,
      String username,
      String action,
      String entity,
      Long entityId,
      LocalDate from,
      LocalDate to,
      String keyword,
      int page,
      int pageSize) {
  }

  public long count(QueryFilter filter) {
    List<Object> params = new ArrayList<>();
    String where = buildWhere(filter, params);
    Long total = jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs" + where, Long.class, params.toArray());
    return total == null ? 0 : total;
  }

  public List<AuditLogView> list(QueryFilter filter) {
    List<Object> params = new ArrayList<>();
    String where = buildWhere(filter, params);
    params.add(filter.pageSize());
    params.add((filter.page() - 1) * filter.pageSize());
    return jdbc.query(
        "SELECT " + COLUMNS + " FROM audit_logs" + where + " ORDER BY id DESC LIMIT ? OFFSET ?",
        (rs, rowNum) -> map(rs),
        params.toArray());
  }

  public List<AuditLogView> recentAll(int limit) {
    return jdbc.query(
        "SELECT " + COLUMNS + " FROM audit_logs ORDER BY id DESC LIMIT ?",
        (rs, rowNum) -> map(rs), limit);
  }

  public List<AuditLogView> recentBySystem(String systemCode, int limit) {
    return jdbc.query(
        "SELECT " + COLUMNS + " FROM audit_logs WHERE system_code = ? ORDER BY id DESC LIMIT ?",
        (rs, rowNum) -> map(rs), systemCode, limit);
  }

  public List<AuditLogView> listByEntity(String entity, long entityId, int limit) {
    return jdbc.query(
        "SELECT " + COLUMNS + " FROM audit_logs WHERE entity = ? AND entity_id = ? ORDER BY id DESC LIMIT ?",
        (rs, rowNum) -> map(rs), entity, entityId, limit);
  }

  public List<String> distinctUsers(String systemCode, String module) {
    List<String> clauses = new ArrayList<>();
    List<Object> params = new ArrayList<>();
    if (systemCode != null && !systemCode.isBlank()) {
      clauses.add("system_code = ?");
      params.add(systemCode.trim());
    }
    if (module != null && !module.isBlank()) {
      clauses.add("module = ?");
      params.add(module.trim());
    }
    String where = clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses);
    return jdbc.queryForList("SELECT DISTINCT username FROM audit_logs" + where + " ORDER BY username",
        String.class, params.toArray());
  }

  private String buildWhere(QueryFilter filter, List<Object> params) {
    List<String> clauses = new ArrayList<>();
    if (filter.systemCode() != null && !filter.systemCode().isBlank()) {
      clauses.add("system_code = ?");
      params.add(filter.systemCode().trim());
    }
    if (filter.module() != null && !filter.module().isBlank()) {
      clauses.add("module = ?");
      params.add(filter.module().trim());
    }
    if (filter.username() != null && !filter.username().isBlank()) {
      clauses.add("username = ?");
      params.add(filter.username().trim());
    }
    if (filter.action() != null && !filter.action().isBlank()) {
      clauses.add("action = ?");
      params.add(filter.action().trim());
    }
    if (filter.entity() != null && !filter.entity().isBlank()) {
      clauses.add("entity = ?");
      params.add(filter.entity().trim());
    }
    if (filter.entityId() != null) {
      clauses.add("entity_id = ?");
      params.add(filter.entityId());
    }
    if (filter.from() != null) {
      clauses.add("created_at >= ?");
      params.add(Timestamp.valueOf(filter.from().atStartOfDay()));
    }
    if (filter.to() != null) {
      clauses.add("created_at < ?");
      params.add(Timestamp.valueOf(filter.to().plusDays(1).atStartOfDay()));
    }
    if (filter.keyword() != null && !filter.keyword().isBlank()) {
      String like = "%" + filter.keyword().trim() + "%";
      clauses.add("(summary LIKE ? OR username LIKE ? OR display_name LIKE ? OR action LIKE ? OR detail LIKE ?)");
      for (int i = 0; i < 5; i += 1) {
        params.add(like);
      }
    }
    return clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses);
  }

  private AuditLogView map(ResultSet rs) throws SQLException {
    long userIdRaw = rs.getLong("user_id");
    Long userId = rs.wasNull() ? null : userIdRaw;
    long entityIdRaw = rs.getLong("entity_id");
    Long entityId = rs.wasNull() ? null : entityIdRaw;
    Timestamp created = rs.getTimestamp("created_at");
    String detailRaw = rs.getString("detail");
    Object detail = null;
    if (detailRaw != null && !detailRaw.isBlank()) {
      try {
        detail = mapper.readValue(detailRaw, new TypeReference<Map<String, Object>>() {
        });
      } catch (Exception ignored) {
        detail = detailRaw;
      }
    }
    return new AuditLogView(
        rs.getLong("id"),
        rs.getString("system_code"),
        rs.getString("module"),
        userId,
        rs.getString("username"),
        rs.getString("display_name"),
        rs.getString("role"),
        rs.getString("action"),
        rs.getString("entity"),
        entityId,
        rs.getString("summary"),
        detail,
        rs.getString("ip"),
        created == null ? null : created.toLocalDateTime());
  }
}
