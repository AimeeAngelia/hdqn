package cn.edu.henu.youth.ledger.event;

import cn.edu.henu.youth.common.Texts;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class EventRepository {

  private static final String SELECT = """
      SELECT e.id, e.name, e.event_date, e.location, e.chief, e.host_camera, e.side_camera,
             e.copywriter, e.typesetter, e.editor, e.duty, e.remark, e.source,
             e.owner_id, e.created_at, e.updated_at,
             u.display_name AS owner_name, u.username AS owner_username
      FROM ledger_events e
      LEFT JOIN users u ON u.id = e.owner_id
      """;

  private static final RowMapper<EventView> MAPPER = EventRepository::map;

  private final JdbcTemplate jdbc;

  public EventRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  private static EventView map(ResultSet rs, int rowNum) throws SQLException {
    long ownerIdRaw = rs.getLong("owner_id");
    Long ownerId = rs.wasNull() ? null : ownerIdRaw;
    Date eventDate = rs.getDate("event_date");
    Timestamp created = rs.getTimestamp("created_at");
    Timestamp updated = rs.getTimestamp("updated_at");
    return new EventView(
        rs.getLong("id"),
        rs.getString("name"),
        eventDate == null ? null : eventDate.toLocalDate(),
        rs.getString("location"),
        rs.getString("chief"),
        rs.getString("host_camera"),
        rs.getString("side_camera"),
        rs.getString("copywriter"),
        rs.getString("typesetter"),
        rs.getString("editor"),
        rs.getString("duty"),
        rs.getString("remark"),
        rs.getString("source"),
        ownerId,
        rs.getString("owner_name"),
        rs.getString("owner_username"),
        created == null ? null : created.toLocalDateTime(),
        updated == null ? null : updated.toLocalDateTime());
  }

  public List<EventView> list(String keyword, Long ownerId) {
    List<Object> params = new ArrayList<>();
    StringBuilder sql = new StringBuilder(SELECT).append(" WHERE 1 = 1");
    if (keyword != null && !keyword.isBlank()) {
      String like = "%" + keyword.trim() + "%";
      sql.append(" AND (e.name LIKE ? OR COALESCE(e.location, '') LIKE ? OR COALESCE(e.chief, '') LIKE ?"
          + " OR COALESCE(e.host_camera, '') LIKE ? OR COALESCE(e.side_camera, '') LIKE ?"
          + " OR COALESCE(e.copywriter, '') LIKE ? OR COALESCE(e.typesetter, '') LIKE ?"
          + " OR COALESCE(e.editor, '') LIKE ? OR COALESCE(e.duty, '') LIKE ? OR COALESCE(e.remark, '') LIKE ?)");
      for (int i = 0; i < 10; i += 1) {
        params.add(like);
      }
    }
    if (ownerId != null) {
      sql.append(" AND e.owner_id = ?");
      params.add(ownerId);
    }
    sql.append(" ORDER BY e.event_date DESC, e.id DESC");
    return jdbc.query(sql.toString(), MAPPER, params.toArray());
  }

  public EventView findById(long id) {
    List<EventView> rows = jdbc.query(SELECT + " WHERE e.id = ?", MAPPER, id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  public long insert(EventInput input, String source, Long ownerId, LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO ledger_events
            (name, event_date, location, chief, host_camera, side_camera, copywriter,
             typesetter, editor, duty, remark, source, owner_id, created_at, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, Statement.RETURN_GENERATED_KEYS);
      ps.setString(1, input.name());
      ps.setDate(2, Date.valueOf(input.eventDate()));
      ps.setString(3, input.location());
      ps.setString(4, input.chief());
      ps.setString(5, input.hostCamera());
      ps.setString(6, input.sideCamera());
      ps.setString(7, input.copywriter());
      ps.setString(8, input.typesetter());
      ps.setString(9, input.editor());
      ps.setString(10, input.duty());
      ps.setString(11, input.remark());
      ps.setString(12, source);
      if (ownerId == null) {
        ps.setNull(13, Types.BIGINT);
      } else {
        ps.setLong(13, ownerId);
      }
      ps.setTimestamp(14, Timestamp.valueOf(now));
      ps.setTimestamp(15, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public void update(long id, EventInput input, LocalDateTime now) {
    jdbc.update("""
        UPDATE ledger_events
        SET name = ?, event_date = ?, location = ?, chief = ?, host_camera = ?, side_camera = ?,
            copywriter = ?, typesetter = ?, editor = ?, duty = ?, remark = ?, updated_at = ?
        WHERE id = ?
        """,
        input.name(), Date.valueOf(input.eventDate()), input.location(), input.chief(),
        input.hostCamera(), input.sideCamera(), input.copywriter(), input.typesetter(),
        input.editor(), input.duty(), input.remark(), Timestamp.valueOf(now), id);
  }

  public void delete(long id) {
    jdbc.update("DELETE FROM ledger_events WHERE id = ?", id);
  }

  public Set<String> dedupeKeys() {
    List<EventView> rows = list(null, null);
    Set<String> keys = new LinkedHashSet<>();
    for (EventView row : rows) {
      keys.add(row.eventDate() + "|" + Texts.normTitle(row.name()));
    }
    return keys;
  }

  public Set<String> distinctPeople() {
    Set<String> people = new LinkedHashSet<>();
    for (String col : List.of("chief", "host_camera", "side_camera", "copywriter", "typesetter", "editor", "duty")) {
      jdbc.queryForList("SELECT DISTINCT " + col + " FROM ledger_events WHERE " + col + " IS NOT NULL AND " + col + " <> ''",
          String.class).forEach(value -> people.addAll(Texts.splitPeople(value)));
    }
    return people;
  }
}
