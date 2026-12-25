package cn.edu.henu.youth.ledger.plan;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class PlanRepository {

  public record PlanRow(
      long id,
      LocalDate plannedDate,
      String title,
      String plannedTypesetter,
      String category,
      String remark,
      Long articleId,
      String source,
      Long ownerId,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
  }

  public record PlanQueryRow(
      PlanRow plan,
      String ownerName,
      String ownerUsername,
      String articleStatus,
      String articleUrl,
      String articlePublisher,
      String articleTypesetter,
      LocalDate articlePublishDate) {
  }

  private static final String SELECT = """
      SELECT p.id, p.planned_date, p.title, p.planned_typesetter, p.category, p.remark,
             p.article_id, p.source, p.owner_id, p.created_at, p.updated_at,
             u.display_name AS owner_name, u.username AS owner_username,
             a.status AS article_status, a.url AS article_url, a.publisher AS article_publisher,
             a.typesetter AS article_typesetter, a.publish_date AS article_publish_date
      FROM ledger_plans p
      LEFT JOIN users u ON u.id = p.owner_id
      LEFT JOIN ledger_articles a ON a.id = p.article_id
      """;

  private static final RowMapper<PlanRow> ROW_MAPPER = PlanRepository::mapRow;
  private static final RowMapper<PlanQueryRow> QUERY_MAPPER = PlanRepository::mapQueryRow;

  private final JdbcTemplate jdbc;

  public PlanRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  private static PlanRow mapRow(ResultSet rs, int rowNum) throws SQLException {
    long articleIdRaw = rs.getLong("article_id");
    Long articleId = rs.wasNull() ? null : articleIdRaw;
    long ownerIdRaw = rs.getLong("owner_id");
    Long ownerId = rs.wasNull() ? null : ownerIdRaw;
    Date planned = rs.getDate("planned_date");
    Timestamp created = rs.getTimestamp("created_at");
    Timestamp updated = rs.getTimestamp("updated_at");
    return new PlanRow(
        rs.getLong("id"),
        planned == null ? null : planned.toLocalDate(),
        rs.getString("title"),
        rs.getString("planned_typesetter"),
        rs.getString("category"),
        rs.getString("remark"),
        articleId,
        rs.getString("source"),
        ownerId,
        created == null ? null : created.toLocalDateTime(),
        updated == null ? null : updated.toLocalDateTime());
  }

  private static PlanQueryRow mapQueryRow(ResultSet rs, int rowNum) throws SQLException {
    Date articlePubDate = rs.getDate("article_publish_date");
    return new PlanQueryRow(
        mapRow(rs, rowNum),
        rs.getString("owner_name"),
        rs.getString("owner_username"),
        rs.getString("article_status"),
        rs.getString("article_url"),
        rs.getString("article_publisher"),
        rs.getString("article_typesetter"),
        articlePubDate == null ? null : articlePubDate.toLocalDate());
  }

  public List<PlanQueryRow> list(YearMonth month, String keyword, Long ownerId) {
    List<Object> params = new ArrayList<>();
    StringBuilder sql = new StringBuilder(SELECT).append(" WHERE 1 = 1");
    if (month != null) {
      sql.append(" AND p.planned_date >= ? AND p.planned_date < ?");
      params.add(Date.valueOf(month.atDay(1)));
      params.add(Date.valueOf(month.plusMonths(1).atDay(1)));
    }
    if (keyword != null && !keyword.isBlank()) {
      String like = "%" + keyword.trim() + "%";
      sql.append(" AND (p.title LIKE ? OR COALESCE(p.planned_typesetter, '') LIKE ?"
          + " OR COALESCE(p.category, '') LIKE ? OR COALESCE(p.remark, '') LIKE ?)");
      for (int i = 0; i < 4; i += 1) {
        params.add(like);
      }
    }
    if (ownerId != null) {
      sql.append(" AND p.owner_id = ?");
      params.add(ownerId);
    }
    sql.append(" ORDER BY p.planned_date ASC, p.id ASC");
    return jdbc.query(sql.toString(), QUERY_MAPPER, params.toArray());
  }

  public List<PlanQueryRow> listByMonth(YearMonth month) {
    return list(month, null, null);
  }

  public List<PlanQueryRow> upcoming(LocalDate today, int limit) {
    return jdbc.query(
        SELECT + " WHERE p.planned_date >= ? AND (a.status IS NULL OR a.status <> 'published')"
            + " ORDER BY p.planned_date ASC, p.id ASC LIMIT ?",
        QUERY_MAPPER, Date.valueOf(today), limit);
  }

  public PlanQueryRow findView(long id) {
    List<PlanQueryRow> rows = jdbc.query(SELECT + " WHERE p.id = ?", QUERY_MAPPER, id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public PlanRow findRow(long id) {
    List<PlanRow> rows = jdbc.query(
        "SELECT id, planned_date, title, planned_typesetter, category, remark, article_id, source,"
            + " owner_id, created_at, updated_at FROM ledger_plans WHERE id = ?",
        ROW_MAPPER, id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public List<PlanRow> unlinked() {
    return jdbc.query(
        "SELECT id, planned_date, title, planned_typesetter, category, remark, article_id, source,"
            + " owner_id, created_at, updated_at FROM ledger_plans WHERE article_id IS NULL ORDER BY planned_date ASC",
        ROW_MAPPER);
  }

  public long insert(LocalDate plannedDate, String title, String plannedTypesetter, String category,
      String remark, String source, Long ownerId, LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO ledger_plans
            (planned_date, title, planned_typesetter, category, remark, source, owner_id, created_at, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, Statement.RETURN_GENERATED_KEYS);
      ps.setDate(1, Date.valueOf(plannedDate));
      ps.setString(2, title);
      ps.setString(3, plannedTypesetter);
      ps.setString(4, category);
      ps.setString(5, remark);
      ps.setString(6, source);
      if (ownerId == null) {
        ps.setNull(7, Types.BIGINT);
      } else {
        ps.setLong(7, ownerId);
      }
      ps.setTimestamp(8, Timestamp.valueOf(now));
      ps.setTimestamp(9, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public void update(long id, LocalDate plannedDate, String title, String plannedTypesetter, String category,
      String remark, LocalDateTime now) {
    jdbc.update("""
        UPDATE ledger_plans
        SET planned_date = ?, title = ?, planned_typesetter = ?, category = ?, remark = ?, updated_at = ?
        WHERE id = ?
        """, Date.valueOf(plannedDate), title, plannedTypesetter, category, remark, Timestamp.valueOf(now), id);
  }

  public void setArticle(long planId, Long articleId, LocalDateTime now) {
    jdbc.update("UPDATE ledger_plans SET article_id = ?, updated_at = ? WHERE id = ?",
        articleId, Timestamp.valueOf(now), planId);
  }

  public void clearByArticleId(long articleId, LocalDateTime now) {
    jdbc.update("UPDATE ledger_plans SET article_id = NULL, updated_at = ? WHERE article_id = ?",
        Timestamp.valueOf(now), articleId);
  }

  public void delete(long id) {
    jdbc.update("DELETE FROM ledger_plans WHERE id = ?", id);
  }

  public List<String> distinctCategories() {
    return jdbc.queryForList(
        "SELECT DISTINCT category FROM ledger_plans WHERE category IS NOT NULL AND category <> '' ORDER BY category",
        String.class);
  }
}
