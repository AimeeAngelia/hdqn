package cn.edu.henu.hdqn.weekly.activity;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class WeeklyActivityRepository {

  public record QueryFilter(
      Long issueId,
      String level,
      Long unitId,
      String status,
      String campus,
      String keyword,
      Long ownerId,
      int page,
      int pageSize) {
  }

  public record ExportFilter(
      List<Long> issueIds,
      List<String> levels,
      List<Long> unitIds,
      List<String> unitNames,
      List<String> statuses,
      List<String> campuses,
      boolean campusMatchAll,
      LocalDate dateFrom,
      LocalDate dateTo,
      List<String> signupModes,
      Boolean hasSpeaker,
      Boolean hasPoster,
      String audienceKeyword,
      String keyword,
      Long ownerId,
      String sortBy) {
  }

  public record StoredRow(
      long issueId,
      String level,
      Long unitId,
      String unitName,
      String jointUnits,
      String title,
      String theme,
      LocalDate activityDate,
      LocalDate endDate,
      String startTime,
      String endTime,
      String timeNote,
      String campuses,
      String locationDetail,
      String hostUnit,
      String organizerUnit,
      String coOrganizerUnit,
      String highlights,
      boolean hasSpeaker,
      String speakersJson,
      String audienceTags,
      String audienceDetail,
      String signupMode,
      String signupChannel,
      String signupDeadline,
      Long signupQrFileId,
      String postersJson,
      String contactName,
      String contactPhone,
      String extraNote,
      String status,
      int sortOrder,
      long ownerId) {
  }

  public record UnitCountRow(Long unitId, String unitName, long count) {
  }

  private static final String SELECT_SQL = """
      SELECT a.id, a.issue_id, i.week_label AS issue_label, a.level, a.unit_id, a.unit_name, a.joint_units,
             a.title, a.theme, a.activity_date, a.end_date, a.start_time, a.end_time, a.time_note,
             a.campuses, a.location_detail, a.host_unit, a.organizer_unit, a.co_organizer_unit,
             a.highlights, a.has_speaker, a.speakers_json, a.audience_tags, a.audience_detail,
             a.signup_mode, a.signup_channel, a.signup_deadline, a.signup_qr_file_id, a.posters_json,
             a.contact_name, a.contact_phone, a.extra_note, a.status, a.review_comment,
             a.reviewer_id, r.display_name AS reviewer_name, a.reviewed_at,
             a.sort_order, a.owner_id, o.display_name AS owner_name, o.username AS owner_username,
             a.created_at, a.updated_at
      FROM weekly_activities a
      LEFT JOIN weekly_issues i ON i.id = a.issue_id
      LEFT JOIN users o ON o.id = a.owner_id
      LEFT JOIN users r ON r.id = a.reviewer_id
      """;

  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;

  public WeeklyActivityRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
    this.jdbc = jdbc;
    this.mapper = mapper;
  }

  public long count(QueryFilter filter) {
    List<Object> params = new ArrayList<>();
    String where = buildWhere(filter, params);
    Long total = jdbc.queryForObject(
        "SELECT COUNT(*) FROM weekly_activities a" + where, Long.class, params.toArray());
    return total == null ? 0 : total;
  }

  public List<WeeklyActivityDtos.ActivityView> list(QueryFilter filter) {
    List<Object> params = new ArrayList<>();
    String where = buildWhere(filter, params);
    params.add(filter.pageSize());
    params.add((filter.page() - 1) * filter.pageSize());
    return jdbc.query(
        SELECT_SQL + where
            + " ORDER BY a.sort_order ASC, a.activity_date ASC, a.start_time ASC, a.id ASC LIMIT ? OFFSET ?",
        (rs, rowNum) -> map(rs),
        params.toArray());
  }

  public List<WeeklyActivityDtos.ActivityView> listForExport(ExportFilter filter) {
    List<String> clauses = new ArrayList<>();
    List<Object> params = new ArrayList<>();

    if (filter.issueIds() != null && !filter.issueIds().isEmpty()) {
      clauses.add("a.issue_id IN (" + placeholders(filter.issueIds().size()) + ")");
      params.addAll(filter.issueIds());
    }
    if (filter.levels() != null && !filter.levels().isEmpty()) {
      clauses.add("a.level IN (" + placeholders(filter.levels().size()) + ")");
      params.addAll(filter.levels());
    }
    if ((filter.unitIds() != null && !filter.unitIds().isEmpty())
        || (filter.unitNames() != null && !filter.unitNames().isEmpty())) {
      List<String> unitOr = new ArrayList<>();
      if (filter.unitIds() != null && !filter.unitIds().isEmpty()) {
        unitOr.add("a.unit_id IN (" + placeholders(filter.unitIds().size()) + ")");
        params.addAll(filter.unitIds());
      }
      if (filter.unitNames() != null && !filter.unitNames().isEmpty()) {
        unitOr.add("a.unit_name IN (" + placeholders(filter.unitNames().size()) + ")");
        params.addAll(filter.unitNames());
      }
      clauses.add("(" + String.join(" OR ", unitOr) + ")");
    }
    if (filter.statuses() != null && !filter.statuses().isEmpty()) {
      clauses.add("a.status IN (" + placeholders(filter.statuses().size()) + ")");
      params.addAll(filter.statuses());
    }
    if (filter.campuses() != null && !filter.campuses().isEmpty()) {
      List<String> campusExprs = new ArrayList<>();
      for (String campus : filter.campuses()) {
        campusExprs.add("a.campuses LIKE ?");
        params.add("%" + campus + "%");
      }
      String joiner = filter.campusMatchAll() ? " AND " : " OR ";
      clauses.add("(" + String.join(joiner, campusExprs) + ")");
    }
    if (filter.dateFrom() != null) {
      clauses.add("a.activity_date >= ?");
      params.add(Date.valueOf(filter.dateFrom()));
    }
    if (filter.dateTo() != null) {
      clauses.add("a.activity_date <= ?");
      params.add(Date.valueOf(filter.dateTo()));
    }
    if (filter.signupModes() != null && !filter.signupModes().isEmpty()) {
      clauses.add("a.signup_mode IN (" + placeholders(filter.signupModes().size()) + ")");
      params.addAll(filter.signupModes());
    }
    if (filter.hasSpeaker() != null) {
      clauses.add("a.has_speaker = ?");
      params.add(filter.hasSpeaker() ? 1 : 0);
    }
    if (filter.hasPoster() != null) {
      if (filter.hasPoster()) {
        clauses.add("(a.posters_json IS NOT NULL AND a.posters_json LIKE '%fileId%')");
      } else {
        clauses.add("(a.posters_json IS NULL OR a.posters_json NOT LIKE '%fileId%')");
      }
    }
    if (filter.audienceKeyword() != null && !filter.audienceKeyword().isBlank()) {
      String like = "%" + filter.audienceKeyword().trim() + "%";
      clauses.add("(a.audience_tags LIKE ? OR COALESCE(a.audience_detail, '') LIKE ?)");
      params.add(like);
      params.add(like);
    }
    if (filter.keyword() != null && !filter.keyword().isBlank()) {
      String like = "%" + filter.keyword().trim() + "%";
      clauses.add("(a.title LIKE ? OR a.theme LIKE ? OR COALESCE(a.highlights, '') LIKE ?"
          + " OR a.unit_name LIKE ? OR a.location_detail LIKE ? OR a.host_unit LIKE ?"
          + " OR a.organizer_unit LIKE ? OR a.contact_name LIKE ?)");
      for (int i = 0; i < 8; i++) {
        params.add(like);
      }
    }
    if (filter.ownerId() != null) {
      clauses.add("a.owner_id = ?");
      params.add(filter.ownerId());
    }

    String where = clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses);
    String orderBy = switch (filter.sortBy() == null ? "date_asc" : filter.sortBy()) {
      case "date_desc" -> " ORDER BY a.activity_date DESC, a.start_time DESC, a.id DESC";
      case "unit_asc" -> " ORDER BY a.level ASC, a.unit_name ASC, a.activity_date ASC, a.id ASC";
      case "created_desc" -> " ORDER BY a.created_at DESC, a.id DESC";
      case "level_date" -> " ORDER BY a.level ASC, a.activity_date ASC, a.start_time ASC, a.id ASC";
      default -> " ORDER BY a.activity_date ASC, a.start_time ASC, a.id ASC";
    };

    return jdbc.query(SELECT_SQL + where + orderBy + " LIMIT 2000",
        (rs, rowNum) -> map(rs), params.toArray());
  }

  private static String placeholders(int count) {
    return String.join(",", java.util.Collections.nCopies(count, "?"));
  }

  public WeeklyActivityDtos.ActivityView findById(long id) {
    List<WeeklyActivityDtos.ActivityView> rows = jdbc.query(
        SELECT_SQL + " WHERE a.id = ?", (rs, rowNum) -> map(rs), id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public int nextSortOrder(long issueId, String level) {
    Integer max = jdbc.queryForObject(
        "SELECT COALESCE(MAX(sort_order), 0) FROM weekly_activities WHERE issue_id = ? AND level = ?",
        Integer.class, issueId, level);
    return (max == null ? 0 : max) + 1;
  }

  public long insert(StoredRow row, LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO weekly_activities (
            issue_id, level, unit_id, unit_name, joint_units, title, theme,
            activity_date, end_date, start_time, end_time, time_note,
            campuses, location_detail, host_unit, organizer_unit, co_organizer_unit,
            highlights, has_speaker, speakers_json, audience_tags, audience_detail,
            signup_mode, signup_channel, signup_deadline, signup_qr_file_id, posters_json,
            contact_name, contact_phone, extra_note, status, sort_order, owner_id, created_at, updated_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, new String[] {"id"});
      ps.setLong(1, row.issueId());
      ps.setString(2, row.level());
      if (row.unitId() == null) {
        ps.setNull(3, Types.BIGINT);
      } else {
        ps.setLong(3, row.unitId());
      }
      ps.setString(4, row.unitName());
      ps.setString(5, row.jointUnits());
      ps.setString(6, row.title());
      ps.setString(7, row.theme());
      ps.setDate(8, Date.valueOf(row.activityDate()));
      if (row.endDate() == null) {
        ps.setNull(9, Types.DATE);
      } else {
        ps.setDate(9, Date.valueOf(row.endDate()));
      }
      ps.setString(10, row.startTime());
      ps.setString(11, row.endTime());
      ps.setString(12, row.timeNote());
      ps.setString(13, row.campuses());
      ps.setString(14, row.locationDetail());
      ps.setString(15, row.hostUnit());
      ps.setString(16, row.organizerUnit());
      ps.setString(17, row.coOrganizerUnit());
      ps.setString(18, row.highlights());
      ps.setInt(19, row.hasSpeaker() ? 1 : 0);
      ps.setString(20, row.speakersJson());
      ps.setString(21, row.audienceTags());
      ps.setString(22, row.audienceDetail());
      ps.setString(23, row.signupMode());
      ps.setString(24, row.signupChannel());
      ps.setString(25, row.signupDeadline());
      if (row.signupQrFileId() == null) {
        ps.setNull(26, Types.BIGINT);
      } else {
        ps.setLong(26, row.signupQrFileId());
      }
      ps.setString(27, row.postersJson());
      ps.setString(28, row.contactName());
      ps.setString(29, row.contactPhone());
      ps.setString(30, row.extraNote());
      ps.setString(31, row.status());
      ps.setInt(32, row.sortOrder());
      ps.setLong(33, row.ownerId());
      Timestamp ts = Timestamp.valueOf(now);
      ps.setTimestamp(34, ts);
      ps.setTimestamp(35, ts);
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public void update(long id, StoredRow row, boolean clearReview, LocalDateTime now) {
    jdbc.update("""
        UPDATE weekly_activities
        SET issue_id = ?, level = ?, unit_id = ?, unit_name = ?, joint_units = ?, title = ?, theme = ?,
            activity_date = ?, end_date = ?, start_time = ?, end_time = ?, time_note = ?,
            campuses = ?, location_detail = ?, host_unit = ?, organizer_unit = ?, co_organizer_unit = ?,
            highlights = ?, has_speaker = ?, speakers_json = ?, audience_tags = ?, audience_detail = ?,
            signup_mode = ?, signup_channel = ?, signup_deadline = ?, signup_qr_file_id = ?, posters_json = ?,
            contact_name = ?, contact_phone = ?, extra_note = ?, status = ?,
            review_comment = CASE WHEN ? = 1 THEN NULL ELSE review_comment END,
            reviewer_id = CASE WHEN ? = 1 THEN NULL ELSE reviewer_id END,
            reviewed_at = CASE WHEN ? = 1 THEN NULL ELSE reviewed_at END,
            updated_at = ?
        WHERE id = ?
        """,
        row.issueId(), row.level(), row.unitId(), row.unitName(), row.jointUnits(), row.title(), row.theme(),
        Date.valueOf(row.activityDate()), row.endDate() == null ? null : Date.valueOf(row.endDate()),
        row.startTime(), row.endTime(), row.timeNote(),
        row.campuses(), row.locationDetail(), row.hostUnit(), row.organizerUnit(), row.coOrganizerUnit(),
        row.highlights(), row.hasSpeaker() ? 1 : 0, row.speakersJson(), row.audienceTags(), row.audienceDetail(),
        row.signupMode(), row.signupChannel(), row.signupDeadline(), row.signupQrFileId(), row.postersJson(),
        row.contactName(), row.contactPhone(), row.extraNote(), row.status(),
        clearReview ? 1 : 0, clearReview ? 1 : 0, clearReview ? 1 : 0,
        Timestamp.valueOf(now), id);
  }

  public void updateReview(long id, String status, String reviewComment, long reviewerId, LocalDateTime now) {
    Timestamp ts = Timestamp.valueOf(now);
    jdbc.update("""
        UPDATE weekly_activities
        SET status = ?, review_comment = ?, reviewer_id = ?, reviewed_at = ?, updated_at = ?
        WHERE id = ?
        """, status, reviewComment, reviewerId, ts, ts, id);
  }

  public void updateSortOrder(long issueId, long activityId, int sortOrder, LocalDateTime now) {
    jdbc.update("UPDATE weekly_activities SET sort_order = ?, updated_at = ? WHERE id = ? AND issue_id = ?",
        sortOrder, Timestamp.valueOf(now), activityId, issueId);
  }

  public void delete(long id) {
    jdbc.update("DELETE FROM weekly_activities WHERE id = ?", id);
  }

  public List<UnitCountRow> countByUnit(long issueId, String level) {
    return jdbc.query("""
        SELECT unit_id, unit_name, COUNT(*) AS cnt
        FROM weekly_activities
        WHERE issue_id = ? AND level = ? AND status <> 'draft'
        GROUP BY unit_id, unit_name
        """, (rs, rowNum) -> {
      long uidRaw = rs.getLong("unit_id");
      Long uid = rs.wasNull() ? null : uidRaw;
      return new UnitCountRow(uid, rs.getString("unit_name"), rs.getLong("cnt"));
    }, issueId, level);
  }

  public List<String> listCampusesByIssue(long issueId) {
    return jdbc.queryForList(
        "SELECT campuses FROM weekly_activities WHERE issue_id = ? AND status <> 'draft'",
        String.class, issueId);
  }

  public long countByIssueAndStatus(long issueId, String status) {
    Long total = jdbc.queryForObject(
        "SELECT COUNT(*) FROM weekly_activities WHERE issue_id = ? AND status = ?",
        Long.class, issueId, status);
    return total == null ? 0 : total;
  }

  public long countByIssueAndLevel(long issueId, String level) {
    Long total = jdbc.queryForObject(
        "SELECT COUNT(*) FROM weekly_activities WHERE issue_id = ? AND level = ?",
        Long.class, issueId, level);
    return total == null ? 0 : total;
  }

  public long countByIssueAndOwner(long issueId, long ownerId) {
    Long total = jdbc.queryForObject(
        "SELECT COUNT(*) FROM weekly_activities WHERE issue_id = ? AND owner_id = ?",
        Long.class, issueId, ownerId);
    return total == null ? 0 : total;
  }

  public long countByIssue(long issueId) {
    Long total = jdbc.queryForObject(
        "SELECT COUNT(*) FROM weekly_activities WHERE issue_id = ?", Long.class, issueId);
    return total == null ? 0 : total;
  }

  private String buildWhere(QueryFilter filter, List<Object> params) {
    List<String> clauses = new ArrayList<>();
    if (filter.issueId() != null) {
      clauses.add("a.issue_id = ?");
      params.add(filter.issueId());
    }
    if (filter.level() != null && !filter.level().isBlank() && !"all".equalsIgnoreCase(filter.level())) {
      clauses.add("a.level = ?");
      params.add(filter.level().trim().toLowerCase());
    }
    if (filter.unitId() != null) {
      clauses.add("a.unit_id = ?");
      params.add(filter.unitId());
    }
    if (filter.status() != null && !filter.status().isBlank() && !"all".equalsIgnoreCase(filter.status())) {
      clauses.add("a.status = ?");
      params.add(filter.status().trim().toLowerCase());
    }
    if (filter.campus() != null && !filter.campus().isBlank() && !"all".equalsIgnoreCase(filter.campus())) {
      clauses.add("a.campuses LIKE ?");
      params.add("%" + filter.campus().trim() + "%");
    }
    if (filter.ownerId() != null) {
      clauses.add("a.owner_id = ?");
      params.add(filter.ownerId());
    }
    if (filter.keyword() != null && !filter.keyword().isBlank()) {
      String like = "%" + filter.keyword().trim() + "%";
      clauses.add("(a.title LIKE ? OR a.theme LIKE ? OR a.unit_name LIKE ? OR a.location_detail LIKE ? OR a.contact_name LIKE ?)");
      for (int i = 0; i < 5; i++) {
        params.add(like);
      }
    }
    return clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses);
  }

  private WeeklyActivityDtos.ActivityView map(ResultSet rs) throws SQLException {
    long unitRaw = rs.getLong("unit_id");
    Long unitId = rs.wasNull() ? null : unitRaw;
    long qrRaw = rs.getLong("signup_qr_file_id");
    Long qrId = rs.wasNull() ? null : qrRaw;
    long reviewerRaw = rs.getLong("reviewer_id");
    Long reviewerId = rs.wasNull() ? null : reviewerRaw;

    Date actDateSql = rs.getDate("activity_date");
    LocalDate actDate = actDateSql == null ? null : actDateSql.toLocalDate();
    Date endDateSql = rs.getDate("end_date");
    LocalDate endDate = endDateSql == null ? null : endDateSql.toLocalDate();
    String startTime = rs.getString("start_time");
    String endTime = rs.getString("end_time");
    String timeNote = rs.getString("time_note");

    Timestamp reviewedTs = rs.getTimestamp("reviewed_at");
    Timestamp createdTs = rs.getTimestamp("created_at");
    Timestamp updatedTs = rs.getTimestamp("updated_at");

    return new WeeklyActivityDtos.ActivityView(
        rs.getLong("id"),
        rs.getLong("issue_id"),
        rs.getString("issue_label"),
        rs.getString("level"),
        unitId,
        rs.getString("unit_name"),
        rs.getString("joint_units"),
        rs.getString("title"),
        rs.getString("theme"),
        actDate,
        endDate,
        startTime,
        endTime,
        timeNote,
        formatActivityTime(actDate, endDate, startTime, endTime, timeNote),
        splitCsv(rs.getString("campuses")),
        rs.getString("location_detail"),
        rs.getString("host_unit"),
        rs.getString("organizer_unit"),
        rs.getString("co_organizer_unit"),
        rs.getString("highlights"),
        rs.getInt("has_speaker") == 1,
        parseSpeakers(rs.getString("speakers_json")),
        splitCsv(rs.getString("audience_tags")),
        rs.getString("audience_detail"),
        rs.getString("signup_mode"),
        rs.getString("signup_channel"),
        rs.getString("signup_deadline"),
        qrId,
        qrId == null ? null : "/api/v1/weekly/files/" + qrId,
        parsePosters(rs.getString("posters_json")),
        rs.getString("contact_name"),
        rs.getString("contact_phone"),
        rs.getString("extra_note"),
        rs.getString("status"),
        rs.getString("review_comment"),
        reviewerId,
        rs.getString("reviewer_name"),
        reviewedTs == null ? null : reviewedTs.toLocalDateTime(),
        rs.getInt("sort_order"),
        rs.getLong("owner_id"),
        rs.getString("owner_name"),
        rs.getString("owner_username"),
        createdTs == null ? null : createdTs.toLocalDateTime(),
        updatedTs == null ? null : updatedTs.toLocalDateTime());
  }

  public static String formatActivityTime(LocalDate startDate, LocalDate endDate,
      String startTime, String endTime, String timeNote) {
    if (startDate == null) {
      return timeNote == null ? "" : timeNote;
    }
    StringBuilder sb = new StringBuilder();
    sb.append(startDate.getMonthValue()).append("月").append(startDate.getDayOfMonth()).append("日");
    if (endDate != null && !endDate.equals(startDate)) {
      sb.append("—").append(endDate.getMonthValue()).append("月").append(endDate.getDayOfMonth()).append("日");
    } else {
      sb.append("（").append(weekdayZh(startDate.getDayOfWeek())).append("）");
    }
    if (startTime != null && !startTime.isBlank()) {
      sb.append(startTime.trim());
      if (endTime != null && !endTime.isBlank()) {
        sb.append("—").append(endTime.trim());
      }
    }
    if (timeNote != null && !timeNote.isBlank()) {
      sb.append("（").append(timeNote.trim()).append("）");
    }
    return sb.toString();
  }

  private static String weekdayZh(DayOfWeek day) {
    return switch (day) {
      case MONDAY -> "周一";
      case TUESDAY -> "周二";
      case WEDNESDAY -> "周三";
      case THURSDAY -> "周四";
      case FRIDAY -> "周五";
      case SATURDAY -> "周六";
      case SUNDAY -> "周日";
    };
  }

  private static List<String> splitCsv(String raw) {
    if (raw == null || raw.isBlank()) {
      return List.of();
    }
    return Arrays.stream(raw.split(","))
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .toList();
  }

  private List<WeeklyActivityDtos.SpeakerItem> parseSpeakers(String json) {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    try {
      return mapper.readValue(json, new TypeReference<List<WeeklyActivityDtos.SpeakerItem>>() {
      });
    } catch (Exception ignored) {
      return List.of();
    }
  }

  private List<WeeklyActivityDtos.PosterItem> parsePosters(String json) {
    if (json == null || json.isBlank()) {
      return List.of();
    }
    try {
      List<WeeklyActivityDtos.PosterItem> raw = mapper.readValue(json,
          new TypeReference<List<WeeklyActivityDtos.PosterItem>>() {
          });
      List<WeeklyActivityDtos.PosterItem> normalized = new ArrayList<>(raw.size());
      for (WeeklyActivityDtos.PosterItem p : raw) {
        String orientation = p.orientation() == null || p.orientation().isBlank() ? "portrait" : p.orientation();
        normalized.add(new WeeklyActivityDtos.PosterItem(
            p.fileId(), "/api/v1/weekly/files/" + p.fileId(), orientation, p.allowArticleUse()));
      }
      return normalized;
    } catch (Exception ignored) {
      return List.of();
    }
  }
}
