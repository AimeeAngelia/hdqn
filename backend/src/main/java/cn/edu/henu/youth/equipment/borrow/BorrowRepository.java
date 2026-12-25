package cn.edu.henu.youth.equipment.borrow;

import cn.edu.henu.youth.common.ClockService;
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
public class BorrowRepository {

  private final JdbcTemplate jdbc;
  private final ClockService clock;

  public BorrowRepository(JdbcTemplate jdbc, ClockService clock) {
    this.jdbc = jdbc;
    this.clock = clock;
  }

  public Map<String, Object> page(String keyword, String status, boolean overdueOnly, Long applicantId,
      int page, int pageSize) {
    LocalDate today = clock.today();
    List<String> where = new ArrayList<>();
    List<Object> args = new ArrayList<>();

    if (keyword != null && !keyword.isBlank()) {
      String kw = "%" + keyword.trim() + "%";
      where.add("(d.code LIKE ? OR d.name LIKE ? OR b.borrower_name LIKE ? OR u.display_name LIKE ?)");
      args.add(kw);
      args.add(kw);
      args.add(kw);
      args.add(kw);
    }
    if (status != null && !status.isBlank() && !"all".equalsIgnoreCase(status.trim())) {
      where.add("b.status = ?");
      args.add(status.trim());
    }
    if (overdueOnly) {
      where.add("b.status = 'approved' AND b.actual_return_date IS NULL AND b.expected_return_date < ?");
      args.add(Date.valueOf(today));
    }
    if (applicantId != null) {
      where.add("b.applicant_id = ?");
      args.add(applicantId);
    }
    String cond = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);

    Long total = jdbc.queryForObject("""
        SELECT COUNT(*) FROM equipment_borrows b
        JOIN equipment_devices d ON d.id = b.device_id
        JOIN users u ON u.id = b.applicant_id
        """ + cond, Long.class, args.toArray());

    String order = overdueOnly ? " ORDER BY b.expected_return_date ASC, b.id DESC" : " ORDER BY b.id DESC";
    List<Object> listArgs = new ArrayList<>(args);
    listArgs.add(pageSize);
    listArgs.add((page - 1) * pageSize);

    List<Map<String, Object>> items = jdbc.query("""
        SELECT b.id, b.device_id, d.code AS device_code, d.name AS device_name, d.model AS device_model,
               b.applicant_id, u.display_name AS applicant_name, b.borrower_name,
               b.department_id, dep.name AS department_name, b.purpose, b.borrow_date,
               b.expected_return_date, b.actual_return_date, b.status,
               b.approver_id, u2.display_name AS approver_name,
               b.condition_out, b.condition_in, b.note, b.reject_reason, b.return_note, b.created_at
        FROM equipment_borrows b
        JOIN equipment_devices d ON d.id = b.device_id
        JOIN users u ON u.id = b.applicant_id
        LEFT JOIN users u2 ON u2.id = b.approver_id
        LEFT JOIN departments dep ON dep.id = b.department_id
        """ + cond + order + " LIMIT ? OFFSET ?", (rs, rowNum) -> mapBorrow(rs, today), listArgs.toArray());

    Map<String, Object> data = new LinkedHashMap<>();
    data.put("items", items);
    data.put("total", total == null ? 0 : total);
    data.put("page", page);
    data.put("page_size", pageSize);
    return data;
  }

  public List<Map<String, Object>> listByDevice(long deviceId) {
    LocalDate today = clock.today();
    return jdbc.query("""
        SELECT b.id, b.device_id, d.code AS device_code, d.name AS device_name, d.model AS device_model,
               b.applicant_id, u.display_name AS applicant_name, b.borrower_name,
               b.department_id, dep.name AS department_name, b.purpose, b.borrow_date,
               b.expected_return_date, b.actual_return_date, b.status,
               b.approver_id, u2.display_name AS approver_name,
               b.condition_out, b.condition_in, b.note, b.reject_reason, b.return_note, b.created_at
        FROM equipment_borrows b
        JOIN equipment_devices d ON d.id = b.device_id
        JOIN users u ON u.id = b.applicant_id
        LEFT JOIN users u2 ON u2.id = b.approver_id
        LEFT JOIN departments dep ON dep.id = b.department_id
        WHERE b.device_id = ?
        ORDER BY b.id DESC
        """, (rs, rowNum) -> mapBorrow(rs, today), deviceId);
  }

  public Map<String, Object> findRaw(long id) {
    List<Map<String, Object>> rows = jdbc.query(
        "SELECT id, device_id, applicant_id, borrower_name, department_id, purpose, borrow_date,"
            + " expected_return_date, actual_return_date, status, approver_id, condition_out, condition_in,"
            + " note, reject_reason, return_note, created_at FROM equipment_borrows WHERE id = ?",
        (rs, rowNum) -> {
          Map<String, Object> m = new LinkedHashMap<>();
          m.put("id", rs.getLong("id"));
          m.put("device_id", rs.getLong("device_id"));
          m.put("applicant_id", rs.getLong("applicant_id"));
          m.put("borrower_name", rs.getString("borrower_name"));
          Date exp = rs.getDate("expected_return_date");
          m.put("expected_return_date", exp == null ? null : exp.toLocalDate());
          Date act = rs.getDate("actual_return_date");
          m.put("actual_return_date", act == null ? null : act.toLocalDate());
          m.put("status", rs.getString("status"));
          return m;
        }, id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public long insert(long deviceId, long applicantId, String borrowerName, Long departmentId, String purpose,
      LocalDate borrowDate, LocalDate expectedReturnDate, String status, Long approverId, String note,
      LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO equipment_borrows
            (device_id, applicant_id, borrower_name, department_id, purpose, borrow_date,
             expected_return_date, status, approver_id, condition_out, note, created_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, '完好', ?, ?)
          """, Statement.RETURN_GENERATED_KEYS);
      ps.setLong(1, deviceId);
      ps.setLong(2, applicantId);
      ps.setString(3, borrowerName);
      if (departmentId == null) {
        ps.setNull(4, Types.BIGINT);
      } else {
        ps.setLong(4, departmentId);
      }
      ps.setString(5, purpose);
      if (borrowDate == null) {
        ps.setNull(6, Types.DATE);
      } else {
        ps.setDate(6, Date.valueOf(borrowDate));
      }
      ps.setDate(7, Date.valueOf(expectedReturnDate));
      ps.setString(8, status);
      if (approverId == null) {
        ps.setNull(9, Types.BIGINT);
      } else {
        ps.setLong(9, approverId);
      }
      ps.setString(10, note);
      ps.setTimestamp(11, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public void approve(long id, LocalDate borrowDate, LocalDate expectedReturnDate, long approverId) {
    jdbc.update("""
        UPDATE equipment_borrows
        SET status = 'approved', borrow_date = ?, expected_return_date = ?, approver_id = ?
        WHERE id = ?
        """, Date.valueOf(borrowDate), Date.valueOf(expectedReturnDate), approverId, id);
  }

  public void reject(long id, String reason) {
    jdbc.update("UPDATE equipment_borrows SET status = 'rejected', reject_reason = ? WHERE id = ?", reason, id);
  }

  public void markReturned(long id, LocalDate actualReturnDate, String conditionIn, String returnNote) {
    jdbc.update("""
        UPDATE equipment_borrows
        SET status = 'returned', actual_return_date = ?, condition_in = ?, return_note = ?
        WHERE id = ?
        """, Date.valueOf(actualReturnDate), conditionIn, returnNote, id);
  }

  public void cancel(long id) {
    jdbc.update("UPDATE equipment_borrows SET status = 'cancelled' WHERE id = ?", id);
  }

  public long countPending(Long applicantId) {
    if (applicantId != null) {
      Long c = jdbc.queryForObject(
          "SELECT COUNT(*) FROM equipment_borrows WHERE status = 'pending' AND applicant_id = ?",
          Long.class, applicantId);
      return c == null ? 0 : c;
    }
    Long c = jdbc.queryForObject("SELECT COUNT(*) FROM equipment_borrows WHERE status = 'pending'", Long.class);
    return c == null ? 0 : c;
  }

  public long countOverdue(Long applicantId) {
    Date today = Date.valueOf(clock.today());
    if (applicantId != null) {
      Long c = jdbc.queryForObject("""
          SELECT COUNT(*) FROM equipment_borrows
          WHERE status = 'approved' AND actual_return_date IS NULL
            AND expected_return_date < ? AND applicant_id = ?
          """, Long.class, today, applicantId);
      return c == null ? 0 : c;
    }
    Long c = jdbc.queryForObject("""
        SELECT COUNT(*) FROM equipment_borrows
        WHERE status = 'approved' AND actual_return_date IS NULL AND expected_return_date < ?
        """, Long.class, today);
    return c == null ? 0 : c;
  }

  public List<Map<String, Object>> overdueList(Long applicantId, int limit) {
    LocalDate today = clock.today();
    String sql = """
        SELECT b.id, b.borrower_name, b.expected_return_date, b.purpose, d.code AS device_code,
               d.name AS device_name, u.display_name AS applicant_name
        FROM equipment_borrows b
        JOIN equipment_devices d ON d.id = b.device_id
        JOIN users u ON u.id = b.applicant_id
        WHERE b.status = 'approved' AND b.actual_return_date IS NULL AND b.expected_return_date < ?
        """ + (applicantId != null ? " AND b.applicant_id = ?" : "")
        + " ORDER BY b.expected_return_date ASC LIMIT ?";
    Object[] args = applicantId != null
        ? new Object[] {Date.valueOf(today), applicantId, limit}
        : new Object[] {Date.valueOf(today), limit};
    return jdbc.query(sql, (rs, rowNum) -> {
      Date exp = rs.getDate("expected_return_date");
      LocalDate expDate = exp == null ? today : exp.toLocalDate();
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", rs.getLong("id"));
      m.put("borrower_name", rs.getString("borrower_name"));
      m.put("expected_return_date", expDate);
      m.put("purpose", rs.getString("purpose"));
      m.put("device_code", rs.getString("device_code"));
      m.put("device_name", rs.getString("device_name"));
      m.put("applicant_name", rs.getString("applicant_name"));
      m.put("overdue_days", Math.max(0, clock.diffDays(expDate, today)));
      return m;
    }, args);
  }

  public List<Map<String, Object>> recent(Long applicantId, int limit) {
    LocalDate today = clock.today();
    String sql = """
        SELECT b.id, b.status, b.borrow_date, b.expected_return_date, b.actual_return_date,
               b.created_at, b.borrower_name, d.code AS device_code, d.name AS device_name
        FROM equipment_borrows b
        JOIN equipment_devices d ON d.id = b.device_id
        """ + (applicantId != null ? " WHERE b.applicant_id = ?" : "")
        + " ORDER BY b.id DESC LIMIT ?";
    Object[] args = applicantId != null ? new Object[] {applicantId, limit} : new Object[] {limit};
    return jdbc.query(sql, (rs, rowNum) -> {
      Date exp = rs.getDate("expected_return_date");
      LocalDate expDate = exp == null ? null : exp.toLocalDate();
      Date act = rs.getDate("actual_return_date");
      Date borrowDate = rs.getDate("borrow_date");
      String status = rs.getString("status");
      boolean isOverdue = "approved".equals(status) && act == null && expDate != null && expDate.isBefore(today);
      Timestamp created = rs.getTimestamp("created_at");
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", rs.getLong("id"));
      m.put("status", status);
      m.put("borrow_date", borrowDate == null ? null : borrowDate.toLocalDate());
      m.put("expected_return_date", expDate);
      m.put("borrower_name", rs.getString("borrower_name"));
      m.put("device_code", rs.getString("device_code"));
      m.put("device_name", rs.getString("device_name"));
      m.put("is_overdue", isOverdue);
      m.put("created_at", created == null ? null : created.toLocalDateTime());
      return m;
    }, args);
  }

  public List<LocalDate> borrowDatesSince(LocalDate since) {
    return jdbc.query(
        "SELECT borrow_date FROM equipment_borrows WHERE borrow_date IS NOT NULL AND borrow_date >= ?",
        (rs, rowNum) -> rs.getDate("borrow_date").toLocalDate(), Date.valueOf(since));
  }

  public List<LocalDate> returnDatesSince(LocalDate since) {
    return jdbc.query(
        "SELECT actual_return_date FROM equipment_borrows WHERE actual_return_date IS NOT NULL AND actual_return_date >= ?",
        (rs, rowNum) -> rs.getDate("actual_return_date").toLocalDate(), Date.valueOf(since));
  }

  private Map<String, Object> mapBorrow(ResultSet rs, LocalDate today) throws SQLException {
    String status = rs.getString("status");
    Date exp = rs.getDate("expected_return_date");
    LocalDate expDate = exp == null ? null : exp.toLocalDate();
    Date act = rs.getDate("actual_return_date");
    Date borrowDate = rs.getDate("borrow_date");
    boolean isOverdue = "approved".equals(status) && act == null && expDate != null && expDate.isBefore(today);
    long overdueDays = isOverdue ? Math.max(0, clock.diffDays(expDate, today)) : 0;

    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", rs.getLong("id"));
    m.put("device_id", rs.getLong("device_id"));
    m.put("device_code", rs.getString("device_code"));
    m.put("device_name", rs.getString("device_name"));
    m.put("device_model", rs.getString("device_model"));
    m.put("applicant_id", rs.getLong("applicant_id"));
    m.put("applicant_name", rs.getString("applicant_name"));
    m.put("borrower_name", rs.getString("borrower_name"));
    long deptId = rs.getLong("department_id");
    m.put("department_id", rs.wasNull() ? null : deptId);
    m.put("department_name", rs.getString("department_name"));
    m.put("purpose", rs.getString("purpose"));
    m.put("borrow_date", borrowDate == null ? null : borrowDate.toLocalDate());
    m.put("expected_return_date", expDate);
    m.put("actual_return_date", act == null ? null : act.toLocalDate());
    m.put("status", status);
    long approverId = rs.getLong("approver_id");
    m.put("approver_id", rs.wasNull() ? null : approverId);
    m.put("approver_name", rs.getString("approver_name"));
    m.put("condition_out", rs.getString("condition_out"));
    m.put("condition_in", rs.getString("condition_in"));
    m.put("note", rs.getString("note"));
    m.put("reject_reason", rs.getString("reject_reason"));
    m.put("return_note", rs.getString("return_note"));
    m.put("is_overdue", isOverdue);
    m.put("overdue_days", overdueDays);
    Timestamp created = rs.getTimestamp("created_at");
    m.put("created_at", created == null ? null : created.toLocalDateTime());
    return m;
  }
}
