package cn.edu.henu.hdqn.ledger.article;

import cn.edu.henu.hdqn.common.Texts;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class ArticleRepository {

  public record PersonCount(String name, long count) {
  }

  public record TitleRow(long id, String title, String status, LocalDate publishDate) {
  }

  private static final String SELECT = """
      SELECT a.id, a.title, a.status, a.url, a.publisher, a.typesetter, a.copywriter, a.photographer, a.source,
             a.publish_date, a.plan_id, a.remark, a.owner_id, a.created_at, a.updated_at,
             p.title AS plan_title, p.planned_date AS plan_date,
             u.display_name AS owner_name, u.username AS owner_username
      FROM ledger_articles a
      LEFT JOIN ledger_plans p ON p.id = a.plan_id
      LEFT JOIN users u ON u.id = a.owner_id
      """;

  private static final RowMapper<ArticleView> MAPPER = ArticleRepository::map;

  private final JdbcTemplate jdbc;

  public ArticleRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  private static ArticleView map(ResultSet rs, int rowNum) throws SQLException {
    long planIdRaw = rs.getLong("plan_id");
    Long planId = rs.wasNull() ? null : planIdRaw;
    long ownerIdRaw = rs.getLong("owner_id");
    Long ownerId = rs.wasNull() ? null : ownerIdRaw;
    Date pubDate = rs.getDate("publish_date");
    Date planDate = rs.getDate("plan_date");
    Timestamp created = rs.getTimestamp("created_at");
    Timestamp updated = rs.getTimestamp("updated_at");
    return new ArticleView(
        rs.getLong("id"),
        rs.getString("title"),
        rs.getString("status"),
        rs.getString("url"),
        rs.getString("publisher"),
        rs.getString("typesetter"),
        rs.getString("copywriter"),
        rs.getString("photographer"),
        rs.getString("source"),
        pubDate == null ? null : pubDate.toLocalDate(),
        planId,
        rs.getString("remark"),
        ownerId,
        rs.getString("owner_name"),
        rs.getString("owner_username"),
        rs.getString("plan_title"),
        planDate == null ? null : planDate.toLocalDate(),
        created == null ? null : created.toLocalDateTime(),
        updated == null ? null : updated.toLocalDateTime());
  }

  public List<ArticleView> list(String status, YearMonth month, String keyword, String person, Long ownerId) {
    List<Object> params = new ArrayList<>();
    StringBuilder sql = new StringBuilder(SELECT).append(" WHERE 1 = 1");

    if (status != null && !status.isBlank() && !"all".equals(status)) {
      sql.append(" AND a.status = ?");
      params.add(status);
    }
    if (month != null && (status == null || status.isBlank() || "all".equals(status) || "published".equals(status))) {
      sql.append(" AND (a.status <> 'published' OR (a.publish_date >= ? AND a.publish_date < ?))");
      params.add(Date.valueOf(month.atDay(1)));
      params.add(Date.valueOf(month.plusMonths(1).atDay(1)));
    }
    if (keyword != null && !keyword.isBlank()) {
      sql.append(" AND (a.title LIKE ? OR COALESCE(a.remark, '') LIKE ? OR COALESCE(a.publisher, '') LIKE ?"
          + " OR COALESCE(a.typesetter, '') LIKE ? OR COALESCE(a.copywriter, '') LIKE ?"
          + " OR COALESCE(a.photographer, '') LIKE ? OR COALESCE(a.source, '') LIKE ?)");
      String like = "%" + keyword.trim() + "%";
      for (int i = 0; i < 7; i += 1) {
        params.add(like);
      }
    }
    if (person != null && !person.isBlank()) {
      String token = "%," + person.trim() + ",%";
      sql.append(" AND (CONCAT(',', COALESCE(a.publisher, ''), ',') LIKE ?"
          + " OR CONCAT(',', COALESCE(a.typesetter, ''), ',') LIKE ?"
          + " OR CONCAT(',', COALESCE(a.copywriter, ''), ',') LIKE ?"
          + " OR CONCAT(',', COALESCE(a.photographer, ''), ',') LIKE ?)");
      for (int i = 0; i < 4; i += 1) {
        params.add(token);
      }
    }
    if (ownerId != null) {
      sql.append(" AND a.owner_id = ?");
      params.add(ownerId);
    }

    sql.append(" ORDER BY COALESCE(a.publish_date, CAST(a.created_at AS DATE)) DESC, a.id DESC");
    return jdbc.query(sql.toString(), MAPPER, params.toArray());
  }

  public ArticleView findById(long id) {
    List<ArticleView> rows = jdbc.query(SELECT + " WHERE a.id = ?", MAPPER, id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public Long findArticleIdByPlanId(long planId) {
    List<Long> ids = jdbc.queryForList("SELECT id FROM ledger_articles WHERE plan_id = ?", Long.class, planId);
    return ids.isEmpty() ? null : ids.get(0);
  }

  public long countPublishedInMonth(YearMonth month) {
    Long count = jdbc.queryForObject(
        "SELECT COUNT(*) FROM ledger_articles WHERE status = 'published' AND publish_date >= ? AND publish_date < ?",
        Long.class, Date.valueOf(month.atDay(1)), Date.valueOf(month.plusMonths(1).atDay(1)));
    return count == null ? 0 : count;
  }

  public long countByStatus(String status) {
    Long count = jdbc.queryForObject("SELECT COUNT(*) FROM ledger_articles WHERE status = ?", Long.class, status);
    return count == null ? 0 : count;
  }

  public long countPublishedByOwnerInMonth(long ownerId, YearMonth month) {
    Long count = jdbc.queryForObject(
        "SELECT COUNT(*) FROM ledger_articles WHERE owner_id = ? AND status = 'published'"
            + " AND publish_date >= ? AND publish_date < ?",
        Long.class, ownerId, Date.valueOf(month.atDay(1)), Date.valueOf(month.plusMonths(1).atDay(1)));
    return count == null ? 0 : count;
  }

  public long countWaitingByOwner(long ownerId) {
    Long count = jdbc.queryForObject(
        "SELECT COUNT(*) FROM ledger_articles WHERE owner_id = ? AND status = 'laid_out'",
        Long.class, ownerId);
    return count == null ? 0 : count;
  }

  public long insert(String title, String status, String url, String publisher, String typesetter,
      String copywriter, String photographer, String source, LocalDate publishDate, Long planId, String remark,
      Long ownerId, LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO ledger_articles
            (title, status, url, publisher, typesetter, copywriter, photographer, source,
             publish_date, plan_id, remark, owner_id, created_at, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, Statement.RETURN_GENERATED_KEYS);
      ps.setString(1, title);
      ps.setString(2, status);
      ps.setString(3, url);
      ps.setString(4, publisher);
      ps.setString(5, typesetter);
      ps.setString(6, copywriter);
      ps.setString(7, photographer);
      ps.setString(8, source);
      if (publishDate == null) {
        ps.setNull(9, Types.DATE);
      } else {
        ps.setDate(9, Date.valueOf(publishDate));
      }
      if (planId == null) {
        ps.setNull(10, Types.BIGINT);
      } else {
        ps.setLong(10, planId);
      }
      ps.setString(11, remark);
      if (ownerId == null) {
        ps.setNull(12, Types.BIGINT);
      } else {
        ps.setLong(12, ownerId);
      }
      ps.setTimestamp(13, Timestamp.valueOf(now));
      ps.setTimestamp(14, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public void update(long id, String title, String status, String url, String publisher, String typesetter,
      String copywriter, String photographer, String source, LocalDate publishDate, String remark, LocalDateTime now) {
    jdbc.update("""
        UPDATE ledger_articles
        SET title = ?, status = ?, url = ?, publisher = ?, typesetter = ?, copywriter = ?,
            photographer = ?, source = ?, publish_date = ?, remark = ?, updated_at = ?
        WHERE id = ?
        """,
        title, status, url, publisher, typesetter, copywriter, photographer, source,
        publishDate == null ? null : Date.valueOf(publishDate), remark, Timestamp.valueOf(now), id);
  }

  public void updatePlanId(long articleId, Long planId) {
    jdbc.update("UPDATE ledger_articles SET plan_id = ? WHERE id = ?", planId, articleId);
  }

  public void clearPlanId(long planId) {
    jdbc.update("UPDATE ledger_articles SET plan_id = NULL WHERE plan_id = ?", planId);
  }

  public void delete(long id) {
    jdbc.update("DELETE FROM ledger_articles WHERE id = ?", id);
  }

  public List<TitleRow> titleIndex() {
    return jdbc.query("SELECT id, title, status, publish_date FROM ledger_articles ORDER BY id ASC",
        (rs, rowNum) -> {
          Date d = rs.getDate("publish_date");
          return new TitleRow(rs.getLong("id"), rs.getString("title"), rs.getString("status"),
              d == null ? null : d.toLocalDate());
        });
  }

  public List<PersonCount> typesetterWorkload(YearMonth month, int limit) {
    List<String> raw = jdbc.queryForList("""
        SELECT typesetter FROM ledger_articles
        WHERE status = 'published' AND publish_date >= ? AND publish_date < ?
        """, String.class, Date.valueOf(month.atDay(1)), Date.valueOf(month.plusMonths(1).atDay(1)));

    Map<String, Long> counter = new HashMap<>();
    for (String value : raw) {
      List<String> names = Texts.splitPeople(value);
      if (names.isEmpty()) {
        counter.merge("未署名", 1L, Long::sum);
      } else {
        for (String name : names) {
          counter.merge(name, 1L, Long::sum);
        }
      }
    }

    return counter.entrySet().stream()
        .sorted(Comparator.<Map.Entry<String, Long>>comparingLong(Map.Entry::getValue)
            .reversed()
            .thenComparing(Map.Entry::getKey))
        .limit(limit)
        .map(entry -> new PersonCount(entry.getKey(), entry.getValue()))
        .toList();
  }

  public List<ArticleView> recentPublished(int limit) {
    return jdbc.query(SELECT + " WHERE a.status = 'published' ORDER BY a.publish_date DESC, a.id DESC LIMIT ?",
        MAPPER, limit);
  }

  public List<ArticleView> waitingList() {
    return jdbc.query(SELECT + " WHERE a.status = 'laid_out' ORDER BY a.updated_at DESC", MAPPER);
  }
}
