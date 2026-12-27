package cn.edu.henu.hdqn.system.user;

import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.SystemRegistry;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

  private final JdbcTemplate jdbc;

  public UserRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<AuthUser> findAuthByUsername(String username) {
    List<AuthUser> rows = jdbc.query(
        "SELECT id, username, display_name, password_hash, is_super_admin, department_id,"
            + " default_unit_type, default_unit_id, phone, active, created_at"
            + " FROM users WHERE username = ?",
        (rs, rowNum) -> mapAuthBase(rs), username);
    if (rows.isEmpty()) {
      return Optional.empty();
    }
    AuthUser base = rows.get(0);
    return Optional.of(withRoles(base, loadRoles(base.id())));
  }

  public Optional<AuthUser> findAuthById(long id) {
    List<AuthUser> rows = jdbc.query(
        "SELECT id, username, display_name, password_hash, is_super_admin, department_id,"
            + " default_unit_type, default_unit_id, phone, active, created_at"
            + " FROM users WHERE id = ?",
        (rs, rowNum) -> mapAuthBase(rs), id);
    if (rows.isEmpty()) {
      return Optional.empty();
    }
    AuthUser base = rows.get(0);
    return Optional.of(withRoles(base, loadRoles(base.id())));
  }

  public Long findIdByUsername(String username) {
    List<Long> ids = jdbc.queryForList("SELECT id FROM users WHERE username = ?", Long.class, username);
    return ids.isEmpty() ? null : ids.get(0);
  }

  public UserView findViewById(long id, String scope) {
    List<UserView> rows = jdbc.query("""
        SELECT u.id, u.username, u.display_name, u.is_super_admin, u.department_id, d.name AS department_name,
               u.default_unit_type, u.default_unit_id,
               CASE
                 WHEN u.default_unit_type = 'school' THEN cu.name
                 WHEN u.default_unit_type = 'college' THEN cl.name
                 ELSE NULL
               END AS default_unit_name,
               u.phone, u.active, u.created_at, u.updated_at
        FROM users u
        LEFT JOIN departments d ON d.id = u.department_id
        LEFT JOIN weekly_committee_units cu ON u.default_unit_type = 'school' AND cu.id = u.default_unit_id
        LEFT JOIN weekly_colleges cl ON u.default_unit_type = 'college' AND cl.id = u.default_unit_id
        WHERE u.id = ?
        """, (rs, rowNum) -> mapViewBase(rs), id);
    if (rows.isEmpty()) {
      return null;
    }
    UserView base = rows.get(0);
    Map<String, String> roles = loadRoles(base.id());
    return enrichView(base, roles, scope);
  }

  public List<UserView> listByScope(String scope, String keyword, String role, Long departmentId, Boolean active) {
    List<String> where = new ArrayList<>();
    List<Object> params = new ArrayList<>();
    String joinSql = "";

    if (!SystemRegistry.ADMIN.equals(scope)) {
      joinSql = " INNER JOIN user_system_roles usr ON usr.user_id = u.id AND usr.system_code = ?";
      params.add(scope);
      where.add("u.is_super_admin = 0");
      if (role != null && !role.isBlank() && !"all".equalsIgnoreCase(role.trim())) {
        where.add("usr.role = ?");
        params.add(role.trim().toLowerCase());
      }
    } else if (role != null && !role.isBlank() && !"all".equalsIgnoreCase(role.trim())) {
      String rf = role.trim().toLowerCase();
      if (SystemRegistry.ROLE_SUPER_ADMIN.equals(rf)) {
        where.add("u.is_super_admin = 1");
      } else {
        where.add("EXISTS (SELECT 1 FROM user_system_roles ur WHERE ur.user_id = u.id AND ur.role = ?)");
        params.add(rf);
      }
    }

    if (keyword != null && !keyword.isBlank()) {
      String like = "%" + keyword.trim() + "%";
      where.add("(u.username LIKE ? OR u.display_name LIKE ? OR COALESCE(u.phone, '') LIKE ?)");
      params.add(like);
      params.add(like);
      params.add(like);
    }
    if (departmentId != null) {
      where.add("u.department_id = ?");
      params.add(departmentId);
    }
    if (active != null) {
      where.add("u.active = ?");
      params.add(active ? 1 : 0);
    }

    String cond = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);
    List<UserView> bases = jdbc.query("""
        SELECT u.id, u.username, u.display_name, u.is_super_admin, u.department_id, d.name AS department_name,
               u.default_unit_type, u.default_unit_id,
               CASE
                 WHEN u.default_unit_type = 'school' THEN cu.name
                 WHEN u.default_unit_type = 'college' THEN cl.name
                 ELSE NULL
               END AS default_unit_name,
               u.phone, u.active, u.created_at, u.updated_at
        FROM users u
        LEFT JOIN departments d ON d.id = u.department_id
        LEFT JOIN weekly_committee_units cu ON u.default_unit_type = 'school' AND cu.id = u.default_unit_id
        LEFT JOIN weekly_colleges cl ON u.default_unit_type = 'college' AND cl.id = u.default_unit_id
        """ + joinSql + cond + " ORDER BY u.id ASC", (rs, rowNum) -> mapViewBase(rs), params.toArray());

    if (bases.isEmpty()) {
      return List.of();
    }
    Map<Long, Map<String, String>> rolesByUser = loadRolesForUsers(bases.stream().map(UserView::id).toList());
    List<UserView> result = new ArrayList<>(bases.size());
    for (UserView base : bases) {
      result.add(enrichView(base, rolesByUser.getOrDefault(base.id(), Map.of()), scope));
    }
    return result;
  }

  public boolean existsByUsername(String username) {
    Long count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE username = ?", Long.class, username);
    return count != null && count > 0;
  }

  public long countAll() {
    Long count = jdbc.queryForObject("SELECT COUNT(*) FROM users", Long.class);
    return count == null ? 0 : count;
  }

  public long countActive() {
    Long count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE active = 1", Long.class);
    return count == null ? 0 : count;
  }

  public long countActiveSuperAdmins() {
    Long count = jdbc.queryForObject(
        "SELECT COUNT(*) FROM users WHERE is_super_admin = 1 AND active = 1", Long.class);
    return count == null ? 0 : count;
  }

  public long countActiveBySystem(String systemCode) {
    Long count = jdbc.queryForObject("""
        SELECT COUNT(*) FROM user_system_roles usr
        INNER JOIN users u ON u.id = usr.user_id
        WHERE usr.system_code = ? AND u.active = 1 AND u.is_super_admin = 0
        """, Long.class, systemCode);
    return count == null ? 0 : count;
  }

  public long countActiveSystemAdmins(String systemCode) {
    Long count = jdbc.queryForObject("""
        SELECT COUNT(*) FROM user_system_roles usr
        INNER JOIN users u ON u.id = usr.user_id
        WHERE usr.system_code = ? AND usr.role = 'admin' AND u.active = 1 AND u.is_super_admin = 0
        """, Long.class, systemCode);
    return count == null ? 0 : count;
  }

  public long insert(String username, String displayName, String passwordHash, boolean superAdmin,
      Long departmentId, String phone, boolean active, Map<String, String> systemRoles, LocalDateTime now) {
    return insert(username, displayName, passwordHash, superAdmin, departmentId, null, null, phone, active,
        systemRoles, now);
  }

  public long insert(String username, String displayName, String passwordHash, boolean superAdmin,
      Long departmentId, String defaultUnitType, Long defaultUnitId, String phone, boolean active,
      Map<String, String> systemRoles, LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO users
            (username, display_name, password_hash, is_super_admin, department_id, default_unit_type, default_unit_id,
             phone, active, created_at, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, new String[] {"id"});
      ps.setString(1, username);
      ps.setString(2, displayName);
      ps.setString(3, passwordHash);
      ps.setInt(4, superAdmin ? 1 : 0);
      if (departmentId == null) {
        ps.setNull(5, Types.BIGINT);
      } else {
        ps.setLong(5, departmentId);
      }
      if (defaultUnitType == null) {
        ps.setNull(6, Types.VARCHAR);
      } else {
        ps.setString(6, defaultUnitType);
      }
      if (defaultUnitId == null) {
        ps.setNull(7, Types.BIGINT);
      } else {
        ps.setLong(7, defaultUnitId);
      }
      ps.setString(8, phone);
      ps.setInt(9, active ? 1 : 0);
      ps.setTimestamp(10, Timestamp.valueOf(now));
      ps.setTimestamp(11, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    long userId = key == null ? 0 : key.longValue();
    if (userId > 0 && systemRoles != null && !systemRoles.isEmpty()) {
      replaceSystemRoles(userId, systemRoles, now);
    }
    return userId;
  }

  public void update(long id, String displayName, boolean superAdmin, Long departmentId,
      String defaultUnitType, Long defaultUnitId, String phone, boolean active, LocalDateTime now) {
    jdbc.update("""
        UPDATE users
        SET display_name = ?, is_super_admin = ?, department_id = ?, default_unit_type = ?, default_unit_id = ?,
            phone = ?, active = ?, updated_at = ?
        WHERE id = ?
        """, displayName, superAdmin ? 1 : 0, departmentId, defaultUnitType, defaultUnitId,
        phone, active ? 1 : 0, Timestamp.valueOf(now), id);
  }

  public void updateProfile(long id, String displayName, Long departmentId,
      String defaultUnitType, Long defaultUnitId, String phone, boolean active, LocalDateTime now) {
    jdbc.update("""
        UPDATE users
        SET display_name = ?, department_id = ?, default_unit_type = ?, default_unit_id = ?,
            phone = ?, active = ?, updated_at = ?
        WHERE id = ?
        """, displayName, departmentId, defaultUnitType, defaultUnitId,
        phone, active ? 1 : 0, Timestamp.valueOf(now), id);
  }

  public void updateDefaultUnit(long id, String defaultUnitType, Long defaultUnitId, LocalDateTime now) {
    jdbc.update("UPDATE users SET default_unit_type = ?, default_unit_id = ?, updated_at = ? WHERE id = ?",
        defaultUnitType, defaultUnitId, Timestamp.valueOf(now), id);
  }

  public void updatePassword(long id, String passwordHash, LocalDateTime now) {
    jdbc.update("UPDATE users SET password_hash = ?, updated_at = ? WHERE id = ?",
        passwordHash, Timestamp.valueOf(now), id);
  }

  public void delete(long id) {
    jdbc.update("DELETE FROM users WHERE id = ?", id);
  }

  public Map<String, String> loadRoles(long userId) {
    Map<String, String> roles = new LinkedHashMap<>();
    jdbc.query(
        "SELECT system_code, role FROM user_system_roles WHERE user_id = ? ORDER BY system_code ASC",
        rs -> {
          roles.put(rs.getString("system_code"), rs.getString("role"));
        },
        userId);
    return roles;
  }

  public void replaceSystemRoles(long userId, Map<String, String> systemRoles, LocalDateTime now) {
    jdbc.update("DELETE FROM user_system_roles WHERE user_id = ?", userId);
    if (systemRoles == null || systemRoles.isEmpty()) {
      return;
    }
    Timestamp ts = Timestamp.valueOf(now);
    for (Map.Entry<String, String> entry : systemRoles.entrySet()) {
      jdbc.update("""
          INSERT INTO user_system_roles (user_id, system_code, role, created_at)
          VALUES (?, ?, ?, ?)
          """, userId, entry.getKey(), entry.getValue(), ts);
    }
  }

  public void upsertSystemRole(long userId, String systemCode, String role, LocalDateTime now) {
    int updated = jdbc.update(
        "UPDATE user_system_roles SET role = ? WHERE user_id = ? AND system_code = ?",
        role, userId, systemCode);
    if (updated == 0) {
      jdbc.update("""
          INSERT INTO user_system_roles (user_id, system_code, role, created_at)
          VALUES (?, ?, ?, ?)
          """, userId, systemCode, role, Timestamp.valueOf(now));
    }
  }

  public void deleteSystemRole(long userId, String systemCode) {
    jdbc.update("DELETE FROM user_system_roles WHERE user_id = ? AND system_code = ?", userId, systemCode);
  }

  private Map<Long, Map<String, String>> loadRolesForUsers(List<Long> userIds) {
    String placeholders = userIds.stream().map(id -> "?").collect(Collectors.joining(","));
    Map<Long, Map<String, String>> grouped = new HashMap<>();
    jdbc.query(
        "SELECT user_id, system_code, role FROM user_system_roles WHERE user_id IN (" + placeholders
            + ") ORDER BY system_code ASC",
        rs -> {
          long uid = rs.getLong("user_id");
          grouped.computeIfAbsent(uid, k -> new LinkedHashMap<>())
              .put(rs.getString("system_code"), rs.getString("role"));
        },
        userIds.toArray());
    return grouped;
  }

  private AuthUser mapAuthBase(ResultSet rs) throws SQLException {
    long deptRaw = rs.getLong("department_id");
    Long deptId = rs.wasNull() ? null : deptRaw;
    long unitRaw = rs.getLong("default_unit_id");
    Long unitId = rs.wasNull() ? null : unitRaw;
    Timestamp created = rs.getTimestamp("created_at");
    return new AuthUser(
        rs.getLong("id"),
        rs.getString("username"),
        rs.getString("display_name"),
        rs.getInt("is_super_admin") == 1,
        Map.of(),
        deptId,
        rs.getString("default_unit_type"),
        unitId,
        rs.getString("phone"),
        rs.getInt("active") == 1,
        created == null ? null : created.toLocalDateTime(),
        rs.getString("password_hash"));
  }

  private AuthUser withRoles(AuthUser base, Map<String, String> roles) {
    return new AuthUser(base.id(), base.username(), base.displayName(), base.superAdmin(), roles,
        base.departmentId(), base.defaultUnitType(), base.defaultUnitId(),
        base.phone(), base.active(), base.createdAt(), base.passwordHash());
  }

  private UserView mapViewBase(ResultSet rs) throws SQLException {
    long deptRaw = rs.getLong("department_id");
    Long deptId = rs.wasNull() ? null : deptRaw;
    long unitRaw = rs.getLong("default_unit_id");
    Long unitId = rs.wasNull() ? null : unitRaw;
    Timestamp created = rs.getTimestamp("created_at");
    Timestamp updated = rs.getTimestamp("updated_at");
    return new UserView(
        rs.getLong("id"),
        rs.getString("username"),
        rs.getString("display_name"),
        rs.getInt("is_super_admin") == 1,
        Map.of(),
        null,
        false,
        deptId,
        rs.getString("department_name"),
        rs.getString("default_unit_type"),
        unitId,
        rs.getString("default_unit_name"),
        rs.getString("phone"),
        rs.getInt("active") == 1,
        created == null ? null : created.toLocalDateTime(),
        updated == null ? null : updated.toLocalDateTime());
  }

  private UserView enrichView(UserView base, Map<String, String> roles, String scope) {
    Map<String, String> safeRoles = Collections.unmodifiableMap(new LinkedHashMap<>(roles));
    boolean isGlobal = SystemRegistry.ADMIN.equals(scope);
    // 子系统视角不暴露其他系统的具体角色，仅告知是否跨系统共享
    Map<String, String> visibleRoles = isGlobal
        ? safeRoles
        : (safeRoles.containsKey(scope) ? Map.of(scope, safeRoles.get(scope)) : Map.of());
    String scopeRole = base.superAdmin()
        ? SystemRegistry.ROLE_SUPER_ADMIN
        : (isGlobal ? null : safeRoles.get(scope));
    boolean shared = !isGlobal && safeRoles.size() > 1;
    return new UserView(
        base.id(),
        base.username(),
        base.displayName(),
        base.superAdmin(),
        visibleRoles,
        scopeRole,
        shared,
        base.departmentId(),
        base.departmentName(),
        base.defaultUnitType(),
        base.defaultUnitId(),
        base.defaultUnitName(),
        base.phone(),
        base.active(),
        base.createdAt(),
        base.updatedAt());
  }
}
