package cn.edu.henu.hdqn.weekly.file;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class WeeklyFileRepository {

  public record StoredFile(
      long id,
      String originalName,
      String contentType,
      long fileSize,
      String storagePath,
      long uploaderId,
      LocalDateTime createdAt) {

    public WeeklyFileView toView() {
      return new WeeklyFileView(id, originalName, contentType, fileSize,
          "/api/v1/weekly/files/" + id, uploaderId, createdAt);
    }
  }

  private final JdbcTemplate jdbc;

  public WeeklyFileRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public long insert(String originalName, String contentType, long fileSize, String storagePath,
      long uploaderId, LocalDateTime now) {
    KeyHolder keys = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO weekly_files (original_name, content_type, file_size, storage_path, uploader_id, created_at)
          VALUES (?, ?, ?, ?, ?, ?)
          """, new String[] {"id"});
      ps.setString(1, originalName);
      ps.setString(2, contentType);
      ps.setLong(3, fileSize);
      ps.setString(4, storagePath);
      ps.setLong(5, uploaderId);
      ps.setTimestamp(6, Timestamp.valueOf(now));
      return ps;
    }, keys);
    Number key = keys.getKey();
    return key == null ? 0 : key.longValue();
  }

  public StoredFile findById(long id) {
    List<StoredFile> rows = jdbc.query("""
        SELECT id, original_name, content_type, file_size, storage_path, uploader_id, created_at
        FROM weekly_files WHERE id = ?
        """, (rs, rowNum) -> map(rs), id);
    return rows.isEmpty() ? null : rows.get(0);
  }

  private StoredFile map(ResultSet rs) throws SQLException {
    Timestamp created = rs.getTimestamp("created_at");
    return new StoredFile(
        rs.getLong("id"),
        rs.getString("original_name"),
        rs.getString("content_type"),
        rs.getLong("file_size"),
        rs.getString("storage_path"),
        rs.getLong("uploader_id"),
        created == null ? null : created.toLocalDateTime());
  }
}
