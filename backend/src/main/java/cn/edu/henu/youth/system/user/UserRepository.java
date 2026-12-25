package cn.edu.henu.youth.system.user;

import cn.edu.henu.youth.security.AuthUser;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
        "SELECT id, username, display_name, password_hash, role, department_id, phone, active, created_at"
            + " FROM users WHERE username = ?",
        (rs, rowNum) -> mapAuth(rs), username);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
  }

  public Optional<AuthUser> findAuthById(long id) {
    List<AuthUser> rows = jdbc.query(
        "SELECT id, username, display_name, password_hash, role, department_id, phone, active, created_at"
            + " FROM users WHERE id = ?",
        (rs, rowNum) -> mapAuth(rs), id);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
  }

  public UserView findViewById(long id) {
    List<UserView> rows = jdbc.query("""
        SELECT u.id, u.username, u.display_name, u.role, u.department_id, d.name AS department_name,
               u.phone, u.active, u.created_at, u.updated_at
        FROM users u
        LEFT JOIN departments d ON d.id = u.department_id
        WHERE u.id = ?
        """, (rs, rowNum) -> mapView(rs), id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public List<UserView> list(String keyword, String role) {
    List<String> where = new ArrayList<>();
    List<Object> params = new ArrayList<>();
    if (keyword != null && !keyword.isBlank()) {
      String like = "%" + keyword.trim() + "%";
      where.add("(u.username LIKE ? OR u.display_name LIKE ? OR COALESCE(u.phone, '') LIKE ?)");
      params.add(like);
      params.add(like);
      params.add(like);
    }
    if (role != null && !role.isBlank() && !"all".equalsIgnoreCase(role.trim())) {
      where.add("u.role = ?");
      params.add(role.trim());
    }
    String cond = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);
    return jdbc.query("""
        SELECT u.id, u.username, u.display_name, u.role, u.department_id, d.name AS department_name,
               u.phone, u.active, u.created_at, u.updated_at
        FROM users u
        LEFT JOIN departments d ON d.id = u.department_id
        """ + cond + " ORDER BY u.id ASC", (rs, rowNum) -> mapView(rs), params.toArray());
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

  public long countActiveAdmins() {
    Long count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE role = 'admin' AND active = 1", Long.class);
    return count == null ? 0 : count;
  }

  public long insert(String username, String displayName, String passwordHash, String role,
      Long departmentId, String phone, boolean active, LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO users
            (username, display_name, password_hash, role, department_id, phone, active, created_at, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, Statement.RETURN_GENERATED_KEYS);
      ps.setString(1, username);
      ps.setString(2, displayName);
      ps.setString(3, passwordHash);
      ps.setString(4, role);
      if (departmentId == null) {
        ps.setNull(5, Types.BIGINT);
      } else {
        ps.setLong(5, departmentId);
      }
      ps.setString(6, phone);
      ps.setInt(7, active ? 1 : 0);
      ps.setTimestamp(8, Timestamp.valueOf(now));
      ps.setTimestamp(9, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public void update(long id, String displayName, String role, Long departmentId, String phone,
      boolean active, LocalDateTime now) {
    jdbc.update("""
        UPDATE users SET display_name = ?, role = ?, department_id = ?, phone = ?, active = ?, updated_at = ?
        WHERE id = ?
        """, displayName, role, departmentId, phone, active ? 1 : 0, Timestamp.valueOf(now), id);
  }

  public void updatePassword(long id, String passwordHash, LocalDateTime now) {
    jdbc.update("UPDATE users SET password_hash = ?, updated_at = ? WHERE id = ?",
        passwordHash, Timestamp.valueOf(now), id);
  }

  public void delete(long id) {
    jdbc.update("DELETE FROM users WHERE id = ?", id);
  }

  private AuthUser mapAuth(ResultSet rs) throws SQLException {
    long deptRaw = rs.getLong("department_id");
    Long deptId = rs.wasNull() ? null : deptRaw;
    Timestamp created = rs.getTimestamp("created_at");
    return new AuthUser(
        rs.getLong("id"),
        rs.getString("username"),
        rs.getString("display_name"),
        rs.getString("role"),
        deptId,
        rs.getString("phone"),
        rs.getInt("active") == 1,
        created == null ? null : created.toLocalDateTime(),
        rs.getString("password_hash"));
  }

  private UserView mapView(ResultSet rs) throws SQLException {
    long deptRaw = rs.getLong("department_id");
    Long deptId = rs.wasNull() ? null : deptRaw;
    Timestamp created = rs.getTimestamp("created_at");
    Timestamp updated = rs.getTimestamp("updated_at");
    return new UserView(
        rs.getLong("id"),
        rs.getString("username"),
        rs.getString("display_name"),
        rs.getString("role"),
        deptId,
        rs.getString("department_name"),
        rs.getString("phone"),
        rs.getInt("active") == 1,
        created == null ? null : created.toLocalDateTime(),
        updated == null ? null : updated.toLocalDateTime());
  }
}
