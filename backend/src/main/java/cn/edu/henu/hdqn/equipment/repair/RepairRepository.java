package cn.edu.henu.hdqn.equipment.repair;

import cn.edu.henu.hdqn.common.PageResponse;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class RepairRepository {

  private final JdbcTemplate jdbc;

  public RepairRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public PageResponse<RepairDtos.RepairView> page(String status, String keyword, Long reporterId,
      int page, int pageSize) {
    List<String> where = new ArrayList<>();
    List<Object> args = new ArrayList<>();
    if (status != null && !status.isBlank() && !"all".equalsIgnoreCase(status.trim())) {
      where.add("r.status = ?");
      args.add(status.trim());
    }
    if (keyword != null && !keyword.isBlank()) {
      String kw = "%" + keyword.trim() + "%";
      where.add("(d.code LIKE ? OR d.name LIKE ? OR r.description LIKE ?)");
      args.add(kw);
      args.add(kw);
      args.add(kw);
    }
    if (reporterId != null) {
      where.add("r.reporter_id = ?");
      args.add(reporterId);
    }
    String cond = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);

    Long total = jdbc.queryForObject("""
        SELECT COUNT(*) FROM equipment_repairs r
        JOIN equipment_devices d ON d.id = r.device_id
        """ + cond, Long.class, args.toArray());

    List<Object> listArgs = new ArrayList<>(args);
    listArgs.add(pageSize);
    listArgs.add((page - 1) * pageSize);

    List<RepairDtos.RepairView> items = jdbc.query("""
        SELECT r.id, r.device_id, d.code AS device_code, d.name AS device_name,
               r.reporter_id, u.display_name AS reporter_name,
               r.description, r.status, r.result, r.created_at, r.resolved_at
        FROM equipment_repairs r
        JOIN equipment_devices d ON d.id = r.device_id
        JOIN users u ON u.id = r.reporter_id
        """ + cond + " ORDER BY r.id DESC LIMIT ? OFFSET ?", RepairRepository::mapRepair, listArgs.toArray());

    return new PageResponse<>(items, total == null ? 0 : total, page, pageSize);
  }

  public List<RepairDtos.RepairView> listByDevice(long deviceId) {
    return jdbc.query("""
        SELECT r.id, r.device_id, d.code AS device_code, d.name AS device_name,
               r.reporter_id, u.display_name AS reporter_name,
               r.description, r.status, r.result, r.created_at, r.resolved_at
        FROM equipment_repairs r
        JOIN equipment_devices d ON d.id = r.device_id
        JOIN users u ON u.id = r.reporter_id
        WHERE r.device_id = ?
        ORDER BY r.id DESC
        """, RepairRepository::mapRepair, deviceId);
  }

  public RepairDtos.RepairRaw findRaw(long id) {
    List<RepairDtos.RepairRaw> rows = jdbc.query(
        "SELECT id, device_id, reporter_id, status FROM equipment_repairs WHERE id = ?",
        (rs, rowNum) -> new RepairDtos.RepairRaw(
            rs.getLong("id"), rs.getLong("device_id"), rs.getLong("reporter_id"), rs.getString("status")), id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public long insert(long deviceId, long reporterId, String description, LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO equipment_repairs (device_id, reporter_id, description, status, created_at)
          VALUES (?, ?, ?, 'pending', ?)
          """, Statement.RETURN_GENERATED_KEYS);
      ps.setLong(1, deviceId);
      ps.setLong(2, reporterId);
      ps.setString(3, description);
      ps.setTimestamp(4, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public void resolve(long id, String result, LocalDateTime now) {
    jdbc.update("UPDATE equipment_repairs SET status = 'done', result = ?, resolved_at = ? WHERE id = ?",
        result, Timestamp.valueOf(now), id);
  }

  public void delete(long id) {
    jdbc.update("DELETE FROM equipment_repairs WHERE id = ?", id);
  }

  public long countOpen() {
    Long count = jdbc.queryForObject(
        "SELECT COUNT(*) FROM equipment_repairs WHERE status <> 'done'", Long.class);
    return count == null ? 0 : count;
  }

  private static RepairDtos.RepairView mapRepair(ResultSet rs, int rowNum) throws SQLException {
    Timestamp created = rs.getTimestamp("created_at");
    Timestamp resolved = rs.getTimestamp("resolved_at");
    return new RepairDtos.RepairView(
        rs.getLong("id"),
        rs.getLong("device_id"),
        rs.getString("device_code"),
        rs.getString("device_name"),
        rs.getLong("reporter_id"),
        rs.getString("reporter_name"),
        rs.getString("description"),
        rs.getString("status"),
        rs.getString("result"),
        created == null ? null : created.toLocalDateTime(),
        resolved == null ? null : resolved.toLocalDateTime());
  }
}
