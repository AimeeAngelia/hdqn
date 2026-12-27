package cn.edu.henu.hdqn.system.ops;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.config.AppProperties;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.BackupItemView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.BackupManifest;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.RestoreResultView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.TableCountView;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class DatabaseBackupService {

  private static final Logger log = LoggerFactory.getLogger(DatabaseBackupService.class);

  public static final List<String> TABLE_ORDER = List.of(
      "platform_settings",
      "systems",
      "departments",
      "plan_categories",
      "equipment_categories",
      "equipment_locations",
      "weekly_committee_units",
      "weekly_colleges",
      "users",
      "user_system_roles",
      "audit_logs",
      "ledger_plans",
      "ledger_articles",
      "ledger_events",
      "equipment_devices",
      "equipment_borrows",
      "equipment_repairs",
      "weekly_issues",
      "weekly_files",
      "weekly_activities");

  private static final Set<String> TABLES_WITHOUT_NUMERIC_ID = Set.of("platform_settings", "systems");
  private static final Pattern SAFE_ZIP_NAME = Pattern.compile("^[a-zA-Z0-9._-]+\\.zip$");
  private static final DateTimeFormatter FILE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
  private static final DateTimeFormatter ISO_DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private final DataSource dataSource;
  private final AppProperties properties;
  private final ClockService clock;
  private final ObjectMapper mapper;

  public DatabaseBackupService(DataSource dataSource, AppProperties properties, ClockService clock,
      ObjectMapper mapper) {
    this.dataSource = dataSource;
    this.properties = properties;
    this.clock = clock;
    this.mapper = mapper;
  }

  public Path backupDir() {
    return Paths.get(properties.getDataDir()).toAbsolutePath().normalize().resolve("backups");
  }

  public Path dataDir() {
    return Paths.get(properties.getDataDir()).toAbsolutePath().normalize();
  }

  public Path uploadDir() {
    return Paths.get(properties.getUploadDir()).toAbsolutePath().normalize();
  }

  public synchronized BackupItemView createBackup(String rawLabel, boolean includeUploads) {
    try {
      Files.createDirectories(backupDir());
    } catch (IOException e) {
      throw new IllegalStateException("无法创建备份目录：" + e.getMessage(), e);
    }

    String cleanLabel = sanitizeLabel(rawLabel);
    String stamp = clock.now().format(FILE_STAMP);
    String filename = cleanLabel.isEmpty()
        ? "hdqn-backup-" + stamp + ".zip"
        : "hdqn-backup-" + stamp + "-" + cleanLabel + ".zip";
    Path target = backupDir().resolve(filename);
    // Avoid overwriting if created within the same second
    int seq = 1;
    while (Files.exists(target)) {
      filename = cleanLabel.isEmpty()
          ? "hdqn-backup-" + stamp + "-" + seq + ".zip"
          : "hdqn-backup-" + stamp + "-" + cleanLabel + "-" + seq + ".zip";
      target = backupDir().resolve(filename);
      seq++;
    }

    List<TableCountView> counts = new ArrayList<>();
    long totalRows = 0;
    String engine = "Unknown";
    ObjectNode root = mapper.createObjectNode();
    ObjectNode tablesNode = root.putObject("tables");
    StringBuilder sqlDump = new StringBuilder();
    sqlDump.append("-- HDQN Platform Backup (").append(clock.now().format(ISO_DT)).append(")\n");
    sqlDump.append("SET FOREIGN_KEY_CHECKS = 0;\n\n");

    try (Connection conn = dataSource.getConnection()) {
      engine = detectEngine(conn);
      for (String table : TABLE_ORDER) {
        if (!tableExists(conn, table)) {
          counts.add(new TableCountView(table, 0));
          continue;
        }
        TableExport exp = exportTable(conn, table);
        tablesNode.set(table, exp.json);
        sqlDump.append(exp.sql);
        counts.add(new TableCountView(table, exp.rowCount));
        totalRows += exp.rowCount;
      }
    } catch (SQLException e) {
      throw new IllegalStateException("导出数据库失败：" + e.getMessage(), e);
    }
    sqlDump.append("\nSET FOREIGN_KEY_CHECKS = 1;\n");

    byte[] dbJsonBytes;
    try {
      dbJsonBytes = mapper.writeValueAsBytes(root);
    } catch (IOException e) {
      throw new IllegalStateException("序列化备份 JSON 失败", e);
    }
    String sha256 = sha256Hex(dbJsonBytes);

    int uploadCount = 0;
    Path tempZip = backupDir().resolve(filename + ".tmp");
    try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(tempZip), StandardCharsets.UTF_8)) {
      // 1. database.json
      zos.putNextEntry(new ZipEntry("database.json"));
      zos.write(dbJsonBytes);
      zos.closeEntry();

      // 2. database.sql (human-readable dump)
      zos.putNextEntry(new ZipEntry("database.sql"));
      zos.write(sqlDump.toString().getBytes(StandardCharsets.UTF_8));
      zos.closeEntry();

      // 3. optional uploads/
      if (includeUploads && Files.isDirectory(uploadDir())) {
        try (Stream<Path> walk = Files.walk(uploadDir())) {
          List<Path> files = walk.filter(Files::isRegularFile).toList();
          for (Path file : files) {
            String rel = uploadDir().relativize(file).toString().replace('\\', '/');
            zos.putNextEntry(new ZipEntry("uploads/" + rel));
            Files.copy(file, zos);
            zos.closeEntry();
            uploadCount++;
          }
        }
      }

      // 4. manifest.json
      BackupManifest manifest = new BackupManifest(
          "2.0.0",
          clock.now().format(ISO_DT),
          cleanLabel,
          engine,
          includeUploads,
          counts,
          totalRows,
          uploadCount,
          sha256);
      zos.putNextEntry(new ZipEntry("manifest.json"));
      zos.write(mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(manifest));
      zos.closeEntry();
    } catch (IOException e) {
      safeDelete(tempZip);
      throw new IllegalStateException("写入备份 ZIP 失败：" + e.getMessage(), e);
    }

    try {
      Files.move(tempZip, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException e) {
      try {
        Files.move(tempZip, target, StandardCopyOption.REPLACE_EXISTING);
      } catch (IOException ex) {
        throw new IllegalStateException("保存备份文件失败：" + ex.getMessage(), ex);
      }
    }

    long size = 0;
    try {
      size = Files.size(target);
    } catch (IOException ignored) {
      // ignore
    }
    return new BackupItemView(filename, size, clock.now().format(ISO_DT), cleanLabel, totalRows, includeUploads,
        uploadCount);
  }

  public List<BackupItemView> listBackups() {
    Path dir = backupDir();
    if (!Files.isDirectory(dir)) {
      return List.of();
    }
    List<BackupItemView> items = new ArrayList<>();
    try (Stream<Path> stream = Files.list(dir)) {
      List<Path> zips = stream
          .filter(p -> Files.isRegularFile(p) && SAFE_ZIP_NAME.matcher(p.getFileName().toString()).matches())
          .sorted(Comparator.comparingLong((Path p) -> {
            try {
              return Files.getLastModifiedTime(p).toMillis();
            } catch (IOException e) {
              return 0L;
            }
          }).reversed())
          .toList();
      for (Path zip : zips) {
        items.add(readBackupMeta(zip));
      }
    } catch (IOException e) {
      log.warn("读取备份列表失败：{}", e.getMessage());
    }
    return items;
  }

  public Path resolveSafeBackupFile(String filename) {
    if (filename == null || !SAFE_ZIP_NAME.matcher(filename).matches()) {
      throw ApiException.badRequest("备份文件名无效");
    }
    Path dir = backupDir();
    Path resolved = dir.resolve(filename).normalize();
    if (!resolved.startsWith(dir) || !Files.isRegularFile(resolved)) {
      throw ApiException.notFound("备份文件不存在");
    }
    return resolved;
  }

  public void deleteBackup(String filename) {
    Path file = resolveSafeBackupFile(filename);
    try {
      Files.delete(file);
    } catch (IOException e) {
      throw new IllegalStateException("删除备份文件失败：" + e.getMessage(), e);
    }
  }

  public synchronized RestoreResultView restoreFromExisting(String filename) {
    Path zip = resolveSafeBackupFile(filename);
    return restoreFromZipPath(zip);
  }

  public synchronized RestoreResultView restoreFromUpload(InputStream inputStream) {
    try {
      Files.createDirectories(backupDir());
    } catch (IOException e) {
      throw new IllegalStateException("无法创建临时目录", e);
    }
    Path temp = backupDir().resolve("upload-restore-" + System.currentTimeMillis() + ".zip");
    try (OutputStream out = Files.newOutputStream(temp)) {
      inputStream.transferTo(out);
    } catch (IOException e) {
      safeDelete(temp);
      throw ApiException.badRequest("读取上传备份文件失败：" + e.getMessage());
    }
    try {
      return restoreFromZipPath(temp);
    } finally {
      safeDelete(temp);
    }
  }

  public RestoreResultView restoreFromZipPath(Path zipPath) {
    BackupManifest manifest;
    byte[] dbJsonBytes;
    Map<String, byte[]> uploadEntries = new LinkedHashMap<>();

    try (ZipInputStream zis = new ZipInputStream(Files.newInputStream(zipPath), StandardCharsets.UTF_8)) {
      byte[] manifestBytes = null;
      dbJsonBytes = null;
      ZipEntry entry;
      while ((entry = zis.getNextEntry()) != null) {
        if (entry.isDirectory()) {
          continue;
        }
        String name = entry.getName().replace('\\', '/');
        if (name.contains("..") || name.startsWith("/")) {
          throw ApiException.badRequest("备份包包含非法路径：" + name);
        }
        if ("manifest.json".equals(name)) {
          manifestBytes = readAllBytes(zis);
        } else if ("database.json".equals(name)) {
          dbJsonBytes = readAllBytes(zis);
        } else if (name.startsWith("uploads/")) {
          String rel = name.substring("uploads/".length());
          if (!rel.isBlank()) {
            uploadEntries.put(rel, readAllBytes(zis));
          }
        }
        zis.closeEntry();
      }
      if (manifestBytes == null || dbJsonBytes == null) {
        throw ApiException.badRequest("无效的备份包：缺少 manifest.json 或 database.json");
      }
      manifest = mapper.readValue(manifestBytes, BackupManifest.class);
      String actualSha = sha256Hex(dbJsonBytes);
      if (manifest.dataSha256() != null && !manifest.dataSha256().isBlank()
          && !manifest.dataSha256().equalsIgnoreCase(actualSha)) {
        throw ApiException.badRequest("备份包校验失败：database.json SHA-256 不匹配");
      }
    } catch (ApiException e) {
      throw e;
    } catch (IOException e) {
      throw ApiException.badRequest("无法解析备份 ZIP 文件：" + e.getMessage());
    }

    // Parse database JSON before touching current DB
    JsonNode tablesNode;
    try {
      JsonNode root = mapper.readTree(dbJsonBytes);
      tablesNode = root.path("tables");
      if (!tablesNode.isObject()) {
        throw ApiException.badRequest("备份包 database.json 格式错误：缺少 tables 对象");
      }
    } catch (IOException e) {
      throw ApiException.badRequest("备份包 database.json 解析失败：" + e.getMessage());
    }

    // Always create safety backup before mutating data
    BackupItemView safety = createBackup("auto-before-restore", false);

    long restoredRows = 0;
    try (Connection conn = dataSource.getConnection()) {
      String engine = detectEngine(conn);
      boolean isSqliteEngine = isSqlite(engine);
      if (isSqliteEngine) {
        toggleForeignKeys(conn, engine, false);
      }
      boolean originalAutoCommit = conn.getAutoCommit();
      conn.setAutoCommit(false);
      try {
        if (!isSqliteEngine) {
          toggleForeignKeys(conn, engine, false);
        }
        // Clear in reverse topological order
        for (int i = TABLE_ORDER.size() - 1; i >= 0; i--) {
          String table = TABLE_ORDER.get(i);
          if (tableExists(conn, table)) {
            try (Statement st = conn.createStatement()) {
              st.executeUpdate("DELETE FROM " + table);
            }
          }
        }
        // Insert in forward topological order
        for (String table : TABLE_ORDER) {
          if (!tableExists(conn, table)) {
            continue;
          }
          JsonNode tableData = tablesNode.path(table);
          if (tableData.isMissingNode() || !tableData.isObject()) {
            continue;
          }
          restoredRows += importTable(conn, table, tableData);
          if (!TABLES_WITHOUT_NUMERIC_ID.contains(table)) {
            resetAutoIncrement(conn, engine, table);
          }
        }
        if (!isSqliteEngine) {
          toggleForeignKeys(conn, engine, true);
        }
        conn.commit();
      } catch (Exception e) {
        try {
          conn.rollback();
        } catch (SQLException ignored) {
          // ignore
        }
        if (!isSqliteEngine) {
          try {
            toggleForeignKeys(conn, engine, true);
          } catch (SQLException ignored) {
            // ignore
          }
        }
        throw new IllegalStateException("恢复数据库失败，已自动回滚（安全备份：" + safety.filename() + "）：" + e.getMessage(), e);
      } finally {
        try {
          conn.setAutoCommit(originalAutoCommit);
        } catch (SQLException ignored) {
          // ignore
        }
        if (isSqliteEngine) {
          try {
            toggleForeignKeys(conn, engine, true);
          } catch (SQLException ignored) {
            // ignore
          }
        }
      }
    } catch (SQLException e) {
      throw new IllegalStateException("获取数据库连接失败：" + e.getMessage(), e);
    }

    int restoredFiles = 0;
    if (!uploadEntries.isEmpty()) {
      try {
        Path uDir = uploadDir();
        Files.createDirectories(uDir);
        for (Map.Entry<String, byte[]> item : uploadEntries.entrySet()) {
          Path target = uDir.resolve(item.getKey()).normalize();
          if (!target.startsWith(uDir)) {
            continue;
          }
          Files.createDirectories(target.getParent());
          Files.write(target, item.getValue());
          restoredFiles++;
        }
      } catch (IOException e) {
        log.warn("恢复上传附件时出现异常：{}", e.getMessage());
      }
    }

    return new RestoreResultView(safety.filename(), restoredRows, restoredFiles);
  }

  public long copyAllTables(Connection source, Connection target) throws SQLException {
    String targetEngine = detectEngine(target);
    boolean targetSqlite = isSqlite(targetEngine);
    if (targetSqlite) {
      toggleForeignKeys(target, targetEngine, false);
    }
    boolean origAuto = target.getAutoCommit();
    target.setAutoCommit(false);
    long totalRows = 0;
    try {
      if (!targetSqlite) {
        toggleForeignKeys(target, targetEngine, false);
      }
      for (int i = TABLE_ORDER.size() - 1; i >= 0; i--) {
        String table = TABLE_ORDER.get(i);
        if (tableExists(target, table)) {
          try (Statement st = target.createStatement()) {
            st.executeUpdate("DELETE FROM " + table);
          }
        }
      }
      for (String table : TABLE_ORDER) {
        if (!tableExists(source, table) || !tableExists(target, table)) {
          continue;
        }
        try (Statement st = source.createStatement();
            ResultSet rs = st.executeQuery("SELECT * FROM " + table)) {
          ResultSetMetaData meta = rs.getMetaData();
          int cols = meta.getColumnCount();
          if (cols == 0) {
            continue;
          }
          List<String> colNames = new ArrayList<>(cols);
          StringBuilder placeholders = new StringBuilder();
          for (int i = 1; i <= cols; i++) {
            colNames.add(meta.getColumnLabel(i).toLowerCase());
            if (i > 1) {
              placeholders.append(", ");
            }
            placeholders.append('?');
          }
          String insertSql = "INSERT INTO " + table + " (" + String.join(", ", colNames) + ") VALUES ("
              + placeholders + ")";
          try (PreparedStatement ps = target.prepareStatement(insertSql)) {
            int batch = 0;
            while (rs.next()) {
              for (int i = 1; i <= cols; i++) {
                Object value = rs.getObject(i);
                if (targetSqlite) {
                  if (value instanceof Timestamp ts) {
                    ps.setString(i, ts.toLocalDateTime().format(ISO_DT));
                  } else if (value instanceof Date d) {
                    ps.setString(i, d.toLocalDate().toString());
                  } else if (value instanceof Boolean b) {
                    ps.setInt(i, b ? 1 : 0);
                  } else {
                    ps.setObject(i, value);
                  }
                } else {
                  ps.setObject(i, value);
                }
              }
              ps.addBatch();
              batch++;
              totalRows++;
              if (batch % 200 == 0) {
                ps.executeBatch();
              }
            }
            if (batch % 200 != 0) {
              ps.executeBatch();
            }
          }
        }
        if (!TABLES_WITHOUT_NUMERIC_ID.contains(table)) {
          resetAutoIncrement(target, targetEngine, table);
        }
      }
      if (!targetSqlite) {
        toggleForeignKeys(target, targetEngine, true);
      }
      target.commit();
      return totalRows;
    } catch (Exception e) {
      try {
        target.rollback();
      } catch (SQLException ignored) {
        // ignore
      }
      if (!targetSqlite) {
        try {
          toggleForeignKeys(target, targetEngine, true);
        } catch (SQLException ignored) {
          // ignore
        }
      }
      if (e instanceof SQLException se) {
        throw se;
      }
      throw new SQLException("数据迁移失败：" + e.getMessage(), e);
    } finally {
      try {
        target.setAutoCommit(origAuto);
      } catch (SQLException ignored) {
        // ignore
      }
      if (targetSqlite) {
        try {
          toggleForeignKeys(target, targetEngine, true);
        } catch (SQLException ignored) {
          // ignore
        }
      }
    }
  }

  public List<TableCountView> countAllTables(Connection conn) {
    List<TableCountView> list = new ArrayList<>();
    for (String table : TABLE_ORDER) {
      long count = 0;
      try {
        if (tableExists(conn, table)) {
          try (Statement st = conn.createStatement();
              ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + table)) {
            if (rs.next()) {
              count = rs.getLong(1);
            }
          }
        }
      } catch (SQLException ignored) {
        // keep 0
      }
      list.add(new TableCountView(table, count));
    }
    return list;
  }

  public boolean tableExists(Connection conn, String tableName) throws SQLException {
    DatabaseMetaData meta = conn.getMetaData();
    String catalog = isSqlite(conn) ? null : conn.getCatalog();
    try (ResultSet rs = meta.getTables(catalog, null, tableName, new String[]{"TABLE"})) {
      if (rs.next()) {
        return true;
      }
    }
    try (ResultSet rs = meta.getTables(catalog, null, tableName.toUpperCase(), new String[]{"TABLE"})) {
      return rs.next();
    }
  }

  public String detectEngine(Connection conn) {
    try {
      String product = conn.getMetaData().getDatabaseProductName();
      if (product == null) {
        return "Unknown";
      }
      String lower = product.toLowerCase();
      if (lower.contains("sqlite")) {
        return "SQLite";
      }
      if (lower.contains("h2")) {
        return "H2";
      }
      return product;
    } catch (SQLException e) {
      return "Unknown";
    }
  }

  public boolean isMysql(Connection conn) {
    return detectEngine(conn).toLowerCase().contains("mysql");
  }

  public boolean isSqlite(Connection conn) {
    return isSqlite(detectEngine(conn));
  }

  public boolean isSqlite(String engine) {
    return engine != null && engine.toLowerCase().contains("sqlite");
  }

  private BackupItemView readBackupMeta(Path zip) {
    String filename = zip.getFileName().toString();
    long size = 0;
    String fallbackTime = "";
    try {
      size = Files.size(zip);
      fallbackTime = LocalDateTime.ofInstant(
          Files.getLastModifiedTime(zip).toInstant(), clock.zone()).format(ISO_DT);
    } catch (IOException ignored) {
      // ignore
    }
    try (ZipFile zf = new ZipFile(zip.toFile(), StandardCharsets.UTF_8)) {
      ZipEntry entry = zf.getEntry("manifest.json");
      if (entry != null) {
        try (InputStream is = zf.getInputStream(entry)) {
          BackupManifest m = mapper.readValue(is, BackupManifest.class);
          return new BackupItemView(
              filename,
              size,
              m.createdAt() != null ? m.createdAt() : fallbackTime,
              m.label() != null ? m.label() : "",
              m.totalRows(),
              m.includeUploads(),
              m.uploadFiles());
        }
      }
    } catch (Exception ignored) {
      // ignore unreadable manifest
    }
    return new BackupItemView(filename, size, fallbackTime, "", 0, false, 0);
  }

  private record TableExport(ObjectNode json, String sql, long rowCount) {
  }

  private TableExport exportTable(Connection conn, String table) throws SQLException {
    ObjectNode tableObj = mapper.createObjectNode();
    ArrayNode columnsArr = tableObj.putArray("columns");
    ArrayNode rowsArr = tableObj.putArray("rows");
    StringBuilder sql = new StringBuilder();
    long count = 0;

    try (Statement st = conn.createStatement();
        ResultSet rs = st.executeQuery("SELECT * FROM " + table)) {
      ResultSetMetaData meta = rs.getMetaData();
      int cols = meta.getColumnCount();
      List<String> colNames = new ArrayList<>(cols);
      for (int i = 1; i <= cols; i++) {
        String name = meta.getColumnLabel(i).toLowerCase();
        colNames.add(name);
        columnsArr.add(name);
      }

      while (rs.next()) {
        ArrayNode rowNode = rowsArr.addArray();
        List<String> sqlVals = new ArrayList<>(cols);
        for (int i = 1; i <= cols; i++) {
          Object val = rs.getObject(i);
          if (val == null) {
            rowNode.addNull();
            sqlVals.add("NULL");
          } else if (val instanceof Timestamp ts) {
            String iso = ts.toLocalDateTime().format(ISO_DT);
            rowNode.add(iso);
            sqlVals.add(sqlQuote(iso));
          } else if (val instanceof Date d) {
            String iso = d.toLocalDate().toString();
            rowNode.add(iso);
            sqlVals.add(sqlQuote(iso));
          } else if (val instanceof LocalDateTime ldt) {
            String iso = ldt.format(ISO_DT);
            rowNode.add(iso);
            sqlVals.add(sqlQuote(iso));
          } else if (val instanceof LocalDate ld) {
            String iso = ld.toString();
            rowNode.add(iso);
            sqlVals.add(sqlQuote(iso));
          } else if (val instanceof Boolean b) {
            rowNode.add(b ? 1 : 0);
            sqlVals.add(b ? "1" : "0");
          } else if (val instanceof Number n) {
            if (n instanceof Byte || n instanceof Short || n instanceof Integer || n instanceof Long) {
              rowNode.add(n.longValue());
            } else {
              rowNode.add(n.doubleValue());
            }
            sqlVals.add(n.toString());
          } else {
            String s = val.toString();
            rowNode.add(s);
            sqlVals.add(sqlQuote(s));
          }
        }
        sql.append("INSERT INTO `").append(table).append("` (`")
            .append(String.join("`, `", colNames)).append("`) VALUES (")
            .append(String.join(", ", sqlVals)).append(");\n");
        count++;
      }
    }
    if (count > 0) {
      sql.append('\n');
    }
    return new TableExport(tableObj, sql.toString(), count);
  }

  private long importTable(Connection conn, String table, JsonNode tableData) throws SQLException {
    JsonNode colsNode = tableData.path("columns");
    JsonNode rowsNode = tableData.path("rows");
    if (!colsNode.isArray() || !rowsNode.isArray() || colsNode.isEmpty() || rowsNode.isEmpty()) {
      return 0;
    }

    List<String> cols = new ArrayList<>();
    for (JsonNode c : colsNode) {
      String col = c.asText().trim().toLowerCase();
      if (!col.matches("^[a-z0-9_]+$")) {
        throw new SQLException("非法列名：" + col);
      }
      cols.add(col);
    }

    String placeholders = String.join(", ", cols.stream().map(c -> "?").toList());
    String sql = "INSERT INTO " + table + " (" + String.join(", ", cols) + ") VALUES (" + placeholders + ")";
    long count = 0;

    try (PreparedStatement ps = conn.prepareStatement(sql)) {
      for (JsonNode row : rowsNode) {
        if (!row.isArray()) {
          continue;
        }
        for (int i = 0; i < cols.size(); i++) {
          JsonNode cell = i < row.size() ? row.get(i) : null;
          if (cell == null || cell.isNull()) {
            ps.setObject(i + 1, null);
          } else if (cell.isIntegralNumber()) {
            ps.setLong(i + 1, cell.asLong());
          } else if (cell.isFloatingPointNumber()) {
            ps.setDouble(i + 1, cell.asDouble());
          } else if (cell.isBoolean()) {
            ps.setInt(i + 1, cell.asBoolean() ? 1 : 0);
          } else {
            String text = cell.asText();
            ps.setString(i + 1, text);
          }
        }
        ps.addBatch();
        count++;
        if (count % 200 == 0) {
          ps.executeBatch();
        }
      }
      if (count % 200 != 0) {
        ps.executeBatch();
      }
    }
    return count;
  }

  private void toggleForeignKeys(Connection conn, String engine, boolean enable) throws SQLException {
    String lower = engine == null ? "" : engine.toLowerCase();
    try (Statement st = conn.createStatement()) {
      if (lower.contains("mysql")) {
        st.execute("SET FOREIGN_KEY_CHECKS = " + (enable ? "1" : "0"));
      } else if (lower.contains("sqlite")) {
        st.execute("PRAGMA foreign_keys = " + (enable ? "ON" : "OFF"));
      } else {
        st.execute("SET REFERENTIAL_INTEGRITY " + (enable ? "TRUE" : "FALSE"));
      }
    }
  }

  private void resetAutoIncrement(Connection conn, String engine, String table) throws SQLException {
    long maxId = 0;
    try (Statement st = conn.createStatement();
        ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(id), 0) FROM " + table)) {
      if (rs.next()) {
        maxId = rs.getLong(1);
      }
    }
    String lower = engine == null ? "" : engine.toLowerCase();
    try (Statement st = conn.createStatement()) {
      if (lower.contains("mysql")) {
        st.execute("ALTER TABLE " + table + " AUTO_INCREMENT = " + (maxId + 1));
      } else if (lower.contains("sqlite")) {
        try (PreparedStatement upd = conn.prepareStatement("UPDATE sqlite_sequence SET seq = ? WHERE name = ?")) {
          upd.setLong(1, maxId);
          upd.setString(2, table);
          int affected = upd.executeUpdate();
          if (affected == 0) {
            try (PreparedStatement ins = conn.prepareStatement("INSERT INTO sqlite_sequence (name, seq) VALUES (?, ?)")) {
              ins.setString(1, table);
              ins.setLong(2, maxId);
              ins.executeUpdate();
            }
          }
        }
      } else {
        st.execute("ALTER TABLE " + table + " ALTER COLUMN id RESTART WITH " + (maxId + 1));
      }
    } catch (SQLException e) {
      log.debug("重置表 {} 自增序列失败：{}", table, e.getMessage());
    }
  }

  private String sqlQuote(String value) {
    return "'" + value
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\r", "\\r")
        .replace("\n", "\\n") + "'";
  }

  private String sanitizeLabel(String raw) {
    if (raw == null) {
      return "";
    }
    String cleaned = raw.trim().replaceAll("[^a-zA-Z0-9_-]", "-").replaceAll("-{2,}", "-");
    if (cleaned.startsWith("-")) {
      cleaned = cleaned.substring(1);
    }
    if (cleaned.endsWith("-")) {
      cleaned = cleaned.substring(0, cleaned.length() - 1);
    }
    return cleaned.length() > 32 ? cleaned.substring(0, 32) : cleaned;
  }

  private byte[] readAllBytes(InputStream is) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    is.transferTo(out);
    return out.toByteArray();
  }

  private String sha256Hex(byte[] bytes) {
    try {
      MessageDigest md = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(md.digest(bytes));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 不可用", e);
    }
  }

  private void safeDelete(Path path) {
    try {
      Files.deleteIfExists(path);
    } catch (IOException ignored) {
      // ignore
    }
  }
}
