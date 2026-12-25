package cn.edu.henu.youth.equipment.device;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class DeviceRepository {

  private final JdbcTemplate jdbc;

  public DeviceRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Map<String, Object> page(String keyword, Long categoryId, Long locationId, String status,
      int page, int pageSize) {
    List<String> where = new ArrayList<>();
    List<Object> args = new ArrayList<>();
    if (keyword != null && !keyword.isBlank()) {
      where.add("(d.code LIKE ? OR d.name LIKE ? OR COALESCE(d.model, '') LIKE ?)");
      String kw = "%" + keyword.trim() + "%";
      args.add(kw);
      args.add(kw);
      args.add(kw);
    }
    if (categoryId != null) {
      where.add("d.category_id = ?");
      args.add(categoryId);
    }
    if (locationId != null) {
      where.add("d.location_id = ?");
      args.add(locationId);
    }
    if (status != null && !status.isBlank() && !"all".equalsIgnoreCase(status.trim())) {
      where.add("d.status = ?");
      args.add(status.trim());
    }
    String cond = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);

    Long total = jdbc.queryForObject("SELECT COUNT(*) FROM equipment_devices d" + cond, Long.class, args.toArray());
    List<Object> listArgs = new ArrayList<>(args);
    listArgs.add(pageSize);
    listArgs.add((page - 1) * pageSize);

    List<Map<String, Object>> items = jdbc.query("""
        SELECT d.id, d.code, d.name, d.model, d.spec, d.category_id, c.name AS category_name,
               d.location_id, l.name AS location_name, d.status, d.owner, d.purchase_date,
               d.price, d.supplier, d.note, d.created_at, d.updated_at
        FROM equipment_devices d
        LEFT JOIN equipment_categories c ON c.id = d.category_id
        LEFT JOIN equipment_locations l ON l.id = d.location_id
        """ + cond + " ORDER BY d.id DESC LIMIT ? OFFSET ?", DeviceRepository::mapDevice, listArgs.toArray());

    Map<String, Object> data = new LinkedHashMap<>();
    data.put("items", items);
    data.put("total", total == null ? 0 : total);
    data.put("page", page);
    data.put("page_size", pageSize);
    return data;
  }

  public List<Map<String, Object>> options(String excludeStatus, boolean onlyAvailable) {
    if (excludeStatus != null && !excludeStatus.isBlank()) {
      return jdbc.query(
          "SELECT id, code, name, model, status FROM equipment_devices WHERE status <> ? ORDER BY code ASC",
          (rs, rowNum) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", rs.getLong("id"));
            m.put("code", rs.getString("code"));
            m.put("name", rs.getString("name"));
            m.put("model", rs.getString("model"));
            m.put("status", rs.getString("status"));
            return m;
          }, excludeStatus.trim());
    }
    String sql = onlyAvailable
        ? "SELECT id, code, name, model, status FROM equipment_devices WHERE status = 'available' ORDER BY code ASC"
        : "SELECT id, code, name, model, status FROM equipment_devices ORDER BY code ASC";
    return jdbc.query(sql, (rs, rowNum) -> {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", rs.getLong("id"));
      m.put("code", rs.getString("code"));
      m.put("name", rs.getString("name"));
      m.put("model", rs.getString("model"));
      m.put("status", rs.getString("status"));
      return m;
    });
  }

  public Map<String, Object> findById(long id) {
    List<Map<String, Object>> rows = jdbc.query("""
        SELECT d.id, d.code, d.name, d.model, d.spec, d.category_id, c.name AS category_name,
               d.location_id, l.name AS location_name, d.status, d.owner, d.purchase_date,
               d.price, d.supplier, d.note, d.created_at, d.updated_at
        FROM equipment_devices d
        LEFT JOIN equipment_categories c ON c.id = d.category_id
        LEFT JOIN equipment_locations l ON l.id = d.location_id
        WHERE d.id = ?
        """, DeviceRepository::mapDevice, id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public String statusOf(long id) {
    List<String> rows = jdbc.query("SELECT status FROM equipment_devices WHERE id = ?",
        (rs, i) -> rs.getString("status"), id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public boolean codeExists(String code) {
    Long count = jdbc.queryForObject("SELECT COUNT(*) FROM equipment_devices WHERE code = ?", Long.class, code);
    return count != null && count > 0;
  }

  public long insert(String code, String name, String model, String spec, Long categoryId, Long locationId,
      String owner, LocalDate purchaseDate, BigDecimal price, String supplier, String note, LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO equipment_devices
            (code, name, model, spec, category_id, location_id, status, owner, purchase_date,
             price, supplier, note, created_at, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, 'available', ?, ?, ?, ?, ?, ?, ?)
          """, Statement.RETURN_GENERATED_KEYS);
      ps.setString(1, code);
      ps.setString(2, name);
      ps.setString(3, model);
      ps.setString(4, spec);
      if (categoryId == null) {
        ps.setNull(5, Types.BIGINT);
      } else {
        ps.setLong(5, categoryId);
      }
      if (locationId == null) {
        ps.setNull(6, Types.BIGINT);
      } else {
        ps.setLong(6, locationId);
      }
      ps.setString(7, owner);
      if (purchaseDate == null) {
        ps.setNull(8, Types.DATE);
      } else {
        ps.setDate(8, Date.valueOf(purchaseDate));
      }
      if (price == null) {
        ps.setNull(9, Types.DECIMAL);
      } else {
        ps.setBigDecimal(9, price);
      }
      ps.setString(10, supplier);
      ps.setString(11, note);
      ps.setTimestamp(12, Timestamp.valueOf(now));
      ps.setTimestamp(13, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public void update(long id, String name, String model, String spec, Long categoryId, Long locationId,
      String owner, LocalDate purchaseDate, BigDecimal price, String supplier, String note, LocalDateTime now) {
    jdbc.update("""
        UPDATE equipment_devices
        SET name = ?, model = ?, spec = ?, category_id = ?, location_id = ?, owner = ?,
            purchase_date = ?, price = ?, supplier = ?, note = ?, updated_at = ?
        WHERE id = ?
        """,
        name, model, spec, categoryId, locationId, owner,
        purchaseDate == null ? null : Date.valueOf(purchaseDate), price, supplier, note,
        Timestamp.valueOf(now), id);
  }

  public void setStatus(long id, String status, LocalDateTime now) {
    jdbc.update("UPDATE equipment_devices SET status = ?, updated_at = ? WHERE id = ?",
        status, Timestamp.valueOf(now), id);
  }

  public void delete(long id) {
    jdbc.update("DELETE FROM equipment_devices WHERE id = ?", id);
  }

  public Map<String, Long> statusCounts() {
    Map<String, Long> counts = new LinkedHashMap<>();
    counts.put("available", 0L);
    counts.put("borrowed", 0L);
    counts.put("repair", 0L);
    counts.put("retired", 0L);
    jdbc.query("SELECT status, COUNT(*) AS cnt FROM equipment_devices GROUP BY status", rs -> {
      counts.put(rs.getString("status"), rs.getLong("cnt"));
    });
    return counts;
  }

  public long total() {
    Long count = jdbc.queryForObject("SELECT COUNT(*) FROM equipment_devices", Long.class);
    return count == null ? 0 : count;
  }

  public List<Map<String, Object>> categoryDistribution() {
    return jdbc.query("""
        SELECT c.name AS name, COUNT(*) AS cnt
        FROM equipment_devices d
        JOIN equipment_categories c ON c.id = d.category_id
        WHERE d.status <> 'retired'
        GROUP BY d.category_id, c.name
        ORDER BY cnt DESC
        """, (rs, rowNum) -> {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("name", rs.getString("name"));
      m.put("value", rs.getLong("cnt"));
      return m;
    });
  }

  private static Map<String, Object> mapDevice(ResultSet rs, int rowNum) throws SQLException {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", rs.getLong("id"));
    m.put("code", rs.getString("code"));
    m.put("name", rs.getString("name"));
    m.put("model", rs.getString("model"));
    m.put("spec", rs.getString("spec"));
    long catId = rs.getLong("category_id");
    m.put("category_id", rs.wasNull() ? null : catId);
    m.put("category_name", rs.getString("category_name"));
    long locId = rs.getLong("location_id");
    m.put("location_id", rs.wasNull() ? null : locId);
    m.put("location_name", rs.getString("location_name"));
    m.put("status", rs.getString("status"));
    m.put("owner", rs.getString("owner"));
    Date purchaseDate = rs.getDate("purchase_date");
    m.put("purchase_date", purchaseDate == null ? null : purchaseDate.toLocalDate());
    m.put("price", rs.getBigDecimal("price"));
    m.put("supplier", rs.getString("supplier"));
    m.put("note", rs.getString("note"));
    Timestamp created = rs.getTimestamp("created_at");
    Timestamp updated = rs.getTimestamp("updated_at");
    m.put("created_at", created == null ? null : created.toLocalDateTime());
    m.put("updated_at", updated == null ? null : updated.toLocalDateTime());
    return m;
  }
}
