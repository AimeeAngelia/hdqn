package cn.edu.henu.hdqn.equipment.borrow;

import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.common.PageResponse;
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
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * 范式化借还记录仓储：借用人姓名统一 JOIN users u ON u.id = b.applicant_id 获取。
 */
@Repository
public class BorrowRepository {

  public record OverdueItem(long id, String applicantName, LocalDate expectedReturnDate, String purpose,
      String deviceCode, String deviceName, long overdueDays) {
  }

  public record RecentBorrowItem(long id, String status, LocalDate borrowDate, LocalDate expectedReturnDate,
      String applicantName, String deviceCode, String deviceName, boolean overdue, LocalDateTime createdAt) {
  }

  private final JdbcTemplate jdbc;
  private final ClockService clock;

  public BorrowRepository(JdbcTemplate jdbc, ClockService clock) {
    this.jdbc = jdbc;
    this.clock = clock;
  }

  public PageResponse<BorrowDtos.BorrowView> page(String keyword, String status, boolean overdueOnly,
      Long applicantId, int page, int pageSize) {
    LocalDate today = clock.today();
    List<String> where = new ArrayList<>();
    List<Object> args = new ArrayList<>();

    if (keyword != null && !keyword.isBlank()) {
      String kw = "%" + keyword.trim() + "%";
      where.add("(d.code LIKE ? OR d.name LIKE ? OR u.display_name LIKE ? OR u.username LIKE ?)");
      for (int i = 0; i < 4; i += 1) {
        args.add(kw);
      }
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

    List<BorrowDtos.BorrowView> items = jdbc.query("""
        SELECT b.id, b.device_id, d.code AS device_code, d.name AS device_name, d.model AS device_model,
               b.applicant_id, u.display_name AS applicant_name,
               b.department_id, dep.name AS department_name, b.purpose, b.borrow_date,
               b.expected_return_date, b.actual_return_date, b.status,
               b.approver_id, u2.display_name AS approver_name,
               b.condition_in, b.note, b.reject_reason, b.return_note, b.created_at
        FROM equipment_borrows b
        JOIN equipment_devices d ON d.id = b.device_id
        JOIN users u ON u.id = b.applicant_id
        LEFT JOIN users u2 ON u2.id = b.approver_id
        LEFT JOIN departments dep ON dep.id = b.department_id
        """ + cond + order + " LIMIT ? OFFSET ?", (rs, rowNum) -> mapBorrow(rs, today), listArgs.toArray());

    return new PageResponse<>(items, total == null ? 0 : total, page, pageSize);
  }

  public List<BorrowDtos.BorrowView> listByDevice(long deviceId) {
    LocalDate today = clock.today();
    return jdbc.query("""
        SELECT b.id, b.device_id, d.code AS device_code, d.name AS device_name, d.model AS device_model,
               b.applicant_id, u.display_name AS applicant_name,
               b.department_id, dep.name AS department_name, b.purpose, b.borrow_date,
               b.expected_return_date, b.actual_return_date, b.status,
               b.approver_id, u2.display_name AS approver_name,
               b.condition_in, b.note, b.reject_reason, b.return_note, b.created_at
        FROM equipment_borrows b
        JOIN equipment_devices d ON d.id = b.device_id
        JOIN users u ON u.id = b.applicant_id
        LEFT JOIN users u2 ON u2.id = b.approver_id
        LEFT JOIN departments dep ON dep.id = b.department_id
        WHERE b.device_id = ?
        ORDER BY b.id DESC
        """, (rs, rowNum) -> mapBorrow(rs, today), deviceId);
  }

  public BorrowDtos.BorrowRaw findRaw(long id) {
    List<BorrowDtos.BorrowRaw> rows = jdbc.query("""
        SELECT b.id, b.device_id, b.applicant_id, u.display_name AS applicant_name,
               b.expected_return_date, b.actual_return_date, b.status
        FROM equipment_borrows b
        JOIN users u ON u.id = b.applicant_id
        WHERE b.id = ?
        """, (rs, rowNum) -> {
      Date exp = rs.getDate("expected_return_date");
      Date act = rs.getDate("actual_return_date");
      return new BorrowDtos.BorrowRaw(
          rs.getLong("id"),
          rs.getLong("device_id"),
          rs.getLong("applicant_id"),
          rs.getString("applicant_name"),
          exp == null ? null : exp.toLocalDate(),
          act == null ? null : act.toLocalDate(),
          rs.getString("status"));
    }, id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public long insert(long deviceId, long applicantId, Long departmentId, String purpose,
      LocalDate borrowDate, LocalDate expectedReturnDate, String status, Long approverId, String note,
      LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO equipment_borrows
            (device_id, applicant_id, department_id, purpose, borrow_date,
             expected_return_date, status, approver_id, note, created_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, Statement.RETURN_GENERATED_KEYS);
      ps.setLong(1, deviceId);
      ps.setLong(2, applicantId);
      if (departmentId == null) {
        ps.setNull(3, Types.BIGINT);
      } else {
        ps.setLong(3, departmentId);
      }
      ps.setString(4, purpose);
      if (borrowDate == null) {
        ps.setNull(5, Types.DATE);
      } else {
        ps.setDate(5, Date.valueOf(borrowDate));
      }
      ps.setDate(6, Date.valueOf(expectedReturnDate));
      ps.setString(7, status);
      if (approverId == null) {
        ps.setNull(8, Types.BIGINT);
      } else {
        ps.setLong(8, approverId);
      }
      ps.setString(9, note);
      ps.setTimestamp(10, Timestamp.valueOf(now));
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

  public List<OverdueItem> overdueList(Long applicantId, int limit) {
    LocalDate today = clock.today();
    String sql = """
        SELECT b.id, b.expected_return_date, b.purpose, d.code AS device_code,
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
      return new OverdueItem(
          rs.getLong("id"),
          rs.getString("applicant_name"),
          expDate,
          rs.getString("purpose"),
          rs.getString("device_code"),
          rs.getString("device_name"),
          Math.max(0, clock.diffDays(expDate, today)));
    }, args);
  }

  public List<RecentBorrowItem> recent(Long applicantId, int limit) {
    LocalDate today = clock.today();
    String sql = """
        SELECT b.id, b.status, b.borrow_date, b.expected_return_date, b.actual_return_date,
               b.created_at, u.display_name AS applicant_name, d.code AS device_code, d.name AS device_name
        FROM equipment_borrows b
        JOIN equipment_devices d ON d.id = b.device_id
        JOIN users u ON u.id = b.applicant_id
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
      return new RecentBorrowItem(
          rs.getLong("id"),
          status,
          borrowDate == null ? null : borrowDate.toLocalDate(),
          expDate,
          rs.getString("applicant_name"),
          rs.getString("device_code"),
          rs.getString("device_name"),
          isOverdue,
          created == null ? null : created.toLocalDateTime());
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

  private BorrowDtos.BorrowView mapBorrow(ResultSet rs, LocalDate today) throws SQLException {
    String status = rs.getString("status");
    Date exp = rs.getDate("expected_return_date");
    LocalDate expDate = exp == null ? null : exp.toLocalDate();
    Date act = rs.getDate("actual_return_date");
    Date borrowDate = rs.getDate("borrow_date");
    boolean isOverdue = "approved".equals(status) && act == null && expDate != null && expDate.isBefore(today);
    long overdueDays = isOverdue ? Math.max(0, clock.diffDays(expDate, today)) : 0;
    long deptRaw = rs.getLong("department_id");
    Long deptId = rs.wasNull() ? null : deptRaw;
    long approverRaw = rs.getLong("approver_id");
    Long approverId = rs.wasNull() ? null : approverRaw;
    Timestamp created = rs.getTimestamp("created_at");
    return new BorrowDtos.BorrowView(
        rs.getLong("id"),
        rs.getLong("device_id"),
        rs.getString("device_code"),
        rs.getString("device_name"),
        rs.getString("device_model"),
        rs.getLong("applicant_id"),
        rs.getString("applicant_name"),
        deptId,
        rs.getString("department_name"),
        rs.getString("purpose"),
        borrowDate == null ? null : borrowDate.toLocalDate(),
        expDate,
        act == null ? null : act.toLocalDate(),
        status,
        approverId,
        rs.getString("approver_name"),
        rs.getString("condition_in"),
        rs.getString("note"),
        rs.getString("reject_reason"),
        rs.getString("return_note"),
        isOverdue,
        overdueDays,
        created == null ? null : created.toLocalDateTime());
  }
}
