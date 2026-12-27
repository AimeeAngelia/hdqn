package cn.edu.henu.hdqn.weekly.issue;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class WeeklyIssueRepository {

  private static final String BASE_SELECT = """
      SELECT i.id, i.week_label, i.date_range, i.title_preview, i.status, i.submit_deadline,
             i.intro_text, i.outro_red, i.outro_dark, i.end_word, i.creator_id, i.created_at, i.updated_at,
             COALESCE(SUM(CASE WHEN a.id IS NOT NULL THEN 1 ELSE 0 END), 0) AS total_count,
             COALESCE(SUM(CASE WHEN a.status = 'approved' THEN 1 ELSE 0 END), 0) AS approved_count,
             COALESCE(SUM(CASE WHEN a.status = 'pending' THEN 1 ELSE 0 END), 0) AS pending_count,
             COALESCE(SUM(CASE WHEN a.level = 'school' THEN 1 ELSE 0 END), 0) AS school_count,
             COALESCE(SUM(CASE WHEN a.level = 'college' THEN 1 ELSE 0 END), 0) AS college_count
      FROM weekly_issues i
      LEFT JOIN weekly_activities a ON a.issue_id = i.id
      """;

  private static final String GROUP_BY = """
      GROUP BY i.id, i.week_label, i.date_range, i.title_preview, i.status, i.submit_deadline,
               i.intro_text, i.outro_red, i.outro_dark, i.end_word, i.creator_id, i.created_at, i.updated_at
      """;

  private final JdbcTemplate jdbc;

  public WeeklyIssueRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<WeeklyIssueDtos.IssueView> listAll() {
    return jdbc.query(BASE_SELECT + GROUP_BY + " ORDER BY i.id DESC", (rs, rowNum) -> map(rs));
  }

  public WeeklyIssueDtos.IssueView findById(long id) {
    List<WeeklyIssueDtos.IssueView> rows = jdbc.query(
        BASE_SELECT + " WHERE i.id = ? " + GROUP_BY, (rs, rowNum) -> map(rs), id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public WeeklyIssueDtos.IssueView findActive() {
    List<WeeklyIssueDtos.IssueView> collecting = jdbc.query(
        BASE_SELECT + " WHERE i.status = 'collecting' " + GROUP_BY + " ORDER BY i.id DESC LIMIT 1",
        (rs, rowNum) -> map(rs));
    if (!collecting.isEmpty()) {
      return collecting.get(0);
    }
    List<WeeklyIssueDtos.IssueView> latest = jdbc.query(
        BASE_SELECT + GROUP_BY + " ORDER BY i.id DESC LIMIT 1", (rs, rowNum) -> map(rs));
    return latest.isEmpty() ? null : latest.get(0);
  }

  public List<WeeklyIssueDtos.IssueView> listRecent(int limit) {
    return jdbc.query(BASE_SELECT + GROUP_BY + " ORDER BY i.id DESC LIMIT ?", (rs, rowNum) -> map(rs), limit);
  }

  public long insert(String weekLabel, String dateRange, String titlePreview, String status,
      LocalDateTime submitDeadline, String introText, String outroRed, String outroDark, String endWord,
      Long creatorId, LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO weekly_issues
            (week_label, date_range, title_preview, status, submit_deadline, intro_text, outro_red, outro_dark,
             end_word, creator_id, created_at, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, new String[] {"id"});
      ps.setString(1, weekLabel);
      ps.setString(2, dateRange);
      ps.setString(3, titlePreview);
      ps.setString(4, status);
      if (submitDeadline == null) {
        ps.setNull(5, Types.TIMESTAMP);
      } else {
        ps.setTimestamp(5, Timestamp.valueOf(submitDeadline));
      }
      ps.setString(6, introText);
      ps.setString(7, outroRed);
      ps.setString(8, outroDark);
      ps.setString(9, endWord);
      if (creatorId == null) {
        ps.setNull(10, Types.BIGINT);
      } else {
        ps.setLong(10, creatorId);
      }
      ps.setTimestamp(11, Timestamp.valueOf(now));
      ps.setTimestamp(12, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public void update(long id, String weekLabel, String dateRange, String titlePreview, LocalDateTime submitDeadline,
      String introText, String outroRed, String outroDark, String endWord, LocalDateTime now) {
    jdbc.update("""
        UPDATE weekly_issues
        SET week_label = ?, date_range = ?, title_preview = ?, submit_deadline = ?,
            intro_text = ?, outro_red = ?, outro_dark = ?, end_word = ?, updated_at = ?
        WHERE id = ?
        """, weekLabel, dateRange, titlePreview,
        submitDeadline == null ? null : Timestamp.valueOf(submitDeadline),
        introText, outroRed, outroDark, endWord, Timestamp.valueOf(now), id);
  }

  public void updateStatus(long id, String status, LocalDateTime now) {
    jdbc.update("UPDATE weekly_issues SET status = ?, updated_at = ? WHERE id = ?",
        status, Timestamp.valueOf(now), id);
  }

  public void delete(long id) {
    jdbc.update("DELETE FROM weekly_issues WHERE id = ?", id);
  }

  private WeeklyIssueDtos.IssueView map(ResultSet rs) throws SQLException {
    Timestamp deadline = rs.getTimestamp("submit_deadline");
    Timestamp created = rs.getTimestamp("created_at");
    Timestamp updated = rs.getTimestamp("updated_at");
    long creatorRaw = rs.getLong("creator_id");
    Long creatorId = rs.wasNull() ? null : creatorRaw;
    return new WeeklyIssueDtos.IssueView(
        rs.getLong("id"),
        rs.getString("week_label"),
        rs.getString("date_range"),
        rs.getString("title_preview"),
        rs.getString("status"),
        deadline == null ? null : deadline.toLocalDateTime(),
        rs.getString("intro_text"),
        rs.getString("outro_red"),
        rs.getString("outro_dark"),
        rs.getString("end_word"),
        creatorId,
        rs.getLong("total_count"),
        rs.getLong("approved_count"),
        rs.getLong("pending_count"),
        rs.getLong("school_count"),
        rs.getLong("college_count"),
        created == null ? null : created.toLocalDateTime(),
        updated == null ? null : updated.toLocalDateTime());
  }
}
