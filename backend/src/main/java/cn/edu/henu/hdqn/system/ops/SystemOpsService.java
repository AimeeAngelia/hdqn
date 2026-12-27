package cn.edu.henu.hdqn.system.ops;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.config.SqliteSupportConfig;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditService;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.BackupItemView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.DbConfigInput;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.DbInfoView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.DbSwitchResultView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.DbTestResultView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.RestartResultView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.RuntimeInfoView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.SystemOpsInfoView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.TableCountView;
import cn.edu.henu.hdqn.system.settings.PlatformSettingsService;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Service;

@Service
public class SystemOpsService {

  private static final Logger log = LoggerFactory.getLogger(SystemOpsService.class);
  private static final Pattern MYSQL_URL_PATTERN = Pattern.compile("^jdbc:mysql://([^:/?]+)(?::(\\d+))?/([^?]+)");
  private static final Pattern SAFE_DB_NAME = Pattern.compile("^[a-zA-Z0-9_$-]{1,64}$");

  private final DataSource dataSource;
  private final DatabaseBackupService backups;
  private final AuditService audit;
  private final ConfigurableApplicationContext context;

  public SystemOpsService(DataSource dataSource, DatabaseBackupService backups,
      AuditService audit, ConfigurableApplicationContext context) {
    this.dataSource = dataSource;
    this.backups = backups;
    this.audit = audit;
    this.context = context;
  }

  public Path overrideFile() {
    return backups.dataDir().resolve("db-override.properties");
  }

  public SystemOpsInfoView getInfo() {
    return new SystemOpsInfoView(collectDbInfo(), collectRuntimeInfo());
  }

  public DbTestResultView testConnection(DbConfigInput input) {
    if (input.isSqlite()) {
      return testSqliteConnection(input);
    }
    validateMysqlInput(input);
    String url = buildMysqlUrl(input);
    long t0 = System.currentTimeMillis();
    try (Connection conn = DriverManager.getConnection(url, input.username().trim(), input.password())) {
      long latency = System.currentTimeMillis() - t0;
      String version = readServerVersion(conn);
      boolean hasTables = backups.tableExists(conn, "users");
      long userCount = hasTables ? queryUserCount(conn) : 0;
      String msg = hasTables
          ? "MySQL 连接成功（目标库已存在表结构，含 " + userCount + " 个账号）"
          : "MySQL 连接成功（目标库为空库，可直接初始化并迁移数据）";
      return new DbTestResultView(true, msg, version, latency, hasTables, userCount);
    } catch (SQLException e) {
      long latency = System.currentTimeMillis() - t0;
      return new DbTestResultView(false, "连接失败：" + sanitizeSqlError(e.getMessage()), "", latency, false, 0);
    }
  }

  private DbTestResultView testSqliteConnection(DbConfigInput input) {
    String pathStr = validateSqlitePath(input.sqlitePath());
    long t0 = System.currentTimeMillis();
    try {
      Path path = Paths.get(pathStr).toAbsolutePath().normalize();
      if (path.getParent() != null) {
        Files.createDirectories(path.getParent());
      }
      boolean existed = Files.isRegularFile(path);
      try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + path, sqliteJdbcProps())) {
        long latency = System.currentTimeMillis() - t0;
        String version = readServerVersion(conn);
        boolean hasTables = backups.tableExists(conn, "users");
        long userCount = hasTables ? queryUserCount(conn) : 0;
        String msg = hasTables
            ? "SQLite 可用（文件已存在表结构，含 " + userCount + " 个账号）"
            : existed
                ? "SQLite 文件可读写（暂无表结构，可直接迁移数据）"
                : "SQLite 路径可写（将自动创建单文件数据库）";
        return new DbTestResultView(true, msg, "SQLite " + version, latency, hasTables, userCount);
      }
    } catch (Exception e) {
      long latency = System.currentTimeMillis() - t0;
      return new DbTestResultView(false, "SQLite 检测失败：" + sanitizeSqlError(e.getMessage()), "", latency, false, 0);
    }
  }

  public synchronized DbSwitchResultView switchDatabase(DbConfigInput input, AuthUser actor, String ip) {
    DbTestResultView test = testConnection(input);
    if (!test.reachable()) {
      throw ApiException.badRequest(test.message());
    }

    boolean toSqlite = input.isSqlite();
    String targetUrl;
    String targetDriver;
    String targetUser;
    String targetPass;
    String summaryLabel;

    if (toSqlite) {
      Path path = Paths.get(validateSqlitePath(input.sqlitePath())).toAbsolutePath().normalize();
      targetUrl = "jdbc:sqlite:" + path;
      targetDriver = "org.sqlite.JDBC";
      targetUser = "";
      targetPass = "";
      summaryLabel = "SQLite (" + path + ")";
    } else {
      validateMysqlInput(input);
      targetUrl = buildMysqlUrl(input);
      targetDriver = "com.mysql.cj.jdbc.Driver";
      targetUser = input.username().trim();
      targetPass = input.password();
      summaryLabel = "MySQL (" + input.host().trim() + ":" + input.port() + "/" + input.dbName().trim() + ")";
    }

    long migratedRows = 0;
    if (input.migrateData()) {
      String flywayLoc = toSqlite ? "classpath:db/migration-sqlite" : "classpath:db/migration";
      Flyway.configure()
          .dataSource(targetUrl, targetUser, targetPass)
          .locations(flywayLoc)
          .baselineOnMigrate(true)
          .load()
          .migrate();
      try (Connection source = dataSource.getConnection();
          Connection target = toSqlite
              ? DriverManager.getConnection(targetUrl, sqliteJdbcProps())
              : DriverManager.getConnection(targetUrl, targetUser, targetPass)) {
        migratedRows = backups.copyAllTables(source, target);
      } catch (SQLException e) {
        throw new IllegalStateException("迁移数据到目标数据库失败：" + sanitizeSqlError(e.getMessage()), e);
      }
    }

    Path file = overrideFile();
    try {
      Files.createDirectories(file.getParent());
      String content = "# 由 HDQN 平台总控台自动写入（切换数据库连接）\n"
          + "spring.datasource.url=" + escapePropertiesValue(targetUrl) + "\n"
          + "spring.datasource.driver-class-name=" + escapePropertiesValue(targetDriver) + "\n"
          + "spring.datasource.username=" + escapePropertiesValue(targetUser) + "\n"
          + "spring.datasource.password=" + escapePropertiesValue(targetPass) + "\n";
      Path temp = file.resolveSibling(file.getFileName().toString() + ".tmp");
      Files.writeString(temp, content, StandardCharsets.UTF_8);
      applyOwnerOnlyPermissions(temp);
      try {
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException ex) {
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
      }
      applyOwnerOnlyPermissions(file);
    } catch (IOException e) {
      throw new IllegalStateException("写入数据库覆盖配置失败：" + e.getMessage(), e);
    }

    audit.log(SystemRegistry.ADMIN, "system", actor, "ops.db_switch", "database", null,
        "切换目标数据库至 " + summaryLabel
            + (input.migrateData() ? "（已迁移 " + migratedRows + " 条记录）" : "（未迁移数据）"),
        Map.of("target", summaryLabel, "migrateData", input.migrateData(), "migratedRows", migratedRows),
        ip);
    return new DbSwitchResultView(input.migrateData(), migratedRows, true, file.toString());
  }

  public void clearOverride(AuthUser actor, String ip) {
    try {
      boolean deleted = Files.deleteIfExists(overrideFile());
      audit.log(SystemRegistry.ADMIN, "system", actor, "ops.db_override_clear", "database", null,
          deleted ? "已移除自定义数据库覆盖配置，重启后恢复默认环境变量连接" : "当前无自定义数据库覆盖配置", null, ip);
    } catch (IOException e) {
      throw new IllegalStateException("移除覆盖配置失败：" + e.getMessage(), e);
    }
  }

  public RestartResultView triggerRestart(AuthUser actor, String ip) {
    audit.log(SystemRegistry.ADMIN, "system", actor, "ops.restart", "system", null,
        "从平台总控台发起后端服务优雅重启", null, ip);
    Thread restarter = new Thread(() -> {
      try {
        Thread.sleep(600);
        log.warn("收到总控台重启指令，正在关闭 Spring 上下文以触发容器/systemd 重启...");
        context.close();
        System.exit(0);
      } catch (InterruptedException ignored) {
        Thread.currentThread().interrupt();
      }
    }, "hdqn-graceful-restart");
    restarter.setDaemon(true);
    restarter.start();
    return new RestartResultView(true, "服务将在约 1 秒后优雅重启，请等待容器或 systemd 自动拉起");
  }

  private DbInfoView collectDbInfo() {
    String engine = "Unknown";
    String version = "";
    String host = "embedded";
    String port = "";
    String database = "";
    String username = "";
    int poolActive = 0;
    int poolIdle = 0;
    int poolMax = 0;
    long sizeBytes = 0;
    List<TableCountView> counts = List.of();
    long totalRows = 0;

    HikariDataSource hikari = SqliteSupportConfig.unwrapHikari(dataSource);
    String jdbcUrl = "";
    if (hikari != null) {
      jdbcUrl = hikari.getJdbcUrl() == null ? "" : hikari.getJdbcUrl();
      username = hikari.getUsername() == null ? "" : hikari.getUsername();
      if (jdbcUrl.startsWith("jdbc:mysql://")) {
        host = PlatformSettingsService.extractRegexGroup(MYSQL_URL_PATTERN, jdbcUrl, 1, "127.0.0.1");
        port = PlatformSettingsService.extractRegexGroup(MYSQL_URL_PATTERN, jdbcUrl, 2, "3306");
        database = PlatformSettingsService.extractRegexGroup(MYSQL_URL_PATTERN, jdbcUrl, 3, "");
      } else if (SqliteSupportConfig.isSqliteUrl(jdbcUrl)) {
        host = "本地文件";
        database = SqliteSupportConfig.extractSqliteFilePath(jdbcUrl);
        try {
          Path p = Paths.get(database);
          if (Files.isRegularFile(p)) {
            sizeBytes = Files.size(p);
          }
        } catch (Exception ignored) {
          // keep 0
        }
      } else if (jdbcUrl.startsWith("jdbc:h2:")) {
        host = "内存/本地 H2";
        database = "hdqn";
      }
      poolMax = hikari.getMaximumPoolSize();
      HikariPoolMXBean mx = hikari.getHikariPoolMXBean();
      if (mx != null) {
        poolActive = mx.getActiveConnections();
        poolIdle = mx.getIdleConnections();
      }
    }

    try (Connection conn = dataSource.getConnection()) {
      engine = backups.detectEngine(conn);
      version = readServerVersion(conn);
      if (database.isEmpty() && conn.getCatalog() != null) {
        database = conn.getCatalog();
      }
      counts = backups.countAllTables(conn);
      for (TableCountView tc : counts) {
        totalRows += tc.rows();
      }
      if (backups.isMysql(conn)) {
        try (Statement st = conn.createStatement();
            ResultSet rs = st.executeQuery("""
                SELECT COALESCE(SUM(data_length + index_length), 0)
                FROM information_schema.TABLES
                WHERE table_schema = DATABASE()
                """)) {
          if (rs.next()) {
            sizeBytes = rs.getLong(1);
          }
        } catch (SQLException ignored) {
          // keep 0
        }
      }
    } catch (SQLException e) {
      log.warn("读取数据库状态失败：{}", e.getMessage());
    }

    return new DbInfoView(
        engine, version, host, port, database, username,
        Files.isRegularFile(overrideFile()),
        poolActive, poolIdle, poolMax, counts, totalRows, sizeBytes);
  }

  private RuntimeInfoView collectRuntimeInfo() {
    long uptimeSec = ManagementFactory.getRuntimeMXBean().getUptime() / 1000;
    Runtime rt = Runtime.getRuntime();
    long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
    long maxMb = rt.maxMemory() / (1024 * 1024);
    long uploadFiles = 0;
    long uploadBytes = 0;
    Path uDir = backups.uploadDir();
    if (Files.isDirectory(uDir)) {
      try (Stream<Path> walk = Files.walk(uDir)) {
        for (Path p : walk.filter(Files::isRegularFile).toList()) {
          uploadFiles++;
          try {
            uploadBytes += Files.size(p);
          } catch (IOException ignored) {
            // ignore
          }
        }
      } catch (IOException ignored) {
        // ignore
      }
    }
    List<BackupItemView> backupList = backups.listBackups();
    return new RuntimeInfoView(
        "2.0.0",
        System.getProperty("java.version", ""),
        System.getProperty("os.name", "") + " " + System.getProperty("os.arch", ""),
        uptimeSec,
        usedMb,
        maxMb,
        uDir.toString(),
        uploadFiles,
        uploadBytes,
        backups.dataDir().toString(),
        backupList.size());
  }

  private void validateMysqlInput(DbConfigInput input) {
    if (input.host() == null || input.host().isBlank()) {
      throw ApiException.badRequest("请填写 MySQL 主机地址");
    }
    if (input.port() == null || input.port() < 1 || input.port() > 65535) {
      throw ApiException.badRequest("MySQL 端口需在 1~65535 之间");
    }
    if (input.dbName() == null || !SAFE_DB_NAME.matcher(input.dbName().trim()).matches()) {
      throw ApiException.badRequest("数据库名称格式无效");
    }
    if (input.username() == null || input.username().isBlank()) {
      throw ApiException.badRequest("请填写数据库用户名");
    }
    if (input.password() == null || input.password().isEmpty()) {
      throw ApiException.badRequest("请填写数据库密码");
    }
  }

  private String validateSqlitePath(String rawPath) {
    if (rawPath == null || rawPath.isBlank()) {
      throw ApiException.badRequest("请填写 SQLite 数据库文件路径");
    }
    String trimmed = rawPath.trim();
    if (trimmed.contains("..") || trimmed.contains("\0")) {
      throw ApiException.badRequest("SQLite 文件路径包含非法字符");
    }
    String lower = trimmed.toLowerCase();
    if (!lower.endsWith(".db") && !lower.endsWith(".sqlite") && !lower.endsWith(".sqlite3")) {
      throw ApiException.badRequest("SQLite 文件路径建议以 .db / .sqlite / .sqlite3 结尾");
    }
    return trimmed;
  }

  private Properties sqliteJdbcProps() {
    Properties p = new Properties();
    p.setProperty("date_string_format", "yyyy-MM-dd HH:mm:ss");
    p.setProperty("date_class", "text");
    p.setProperty("busy_timeout", "5000");
    return p;
  }

  private long queryUserCount(Connection conn) throws SQLException {
    try (Statement st = conn.createStatement();
        ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
      return rs.next() ? rs.getLong(1) : 0;
    }
  }

  private String buildMysqlUrl(DbConfigInput input) {
    String host = input.host().trim();
    if (host.contains("/") || host.contains("?") || host.contains(" ")) {
      throw ApiException.badRequest("数据库主机地址格式无效");
    }
    String dbName = input.dbName().trim();
    return "jdbc:mysql://" + host + ":" + input.port() + "/" + dbName
        + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
        + "&useSSL=" + (input.useSsl() ? "true" : "false")
        + "&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true"
        + "&connectTimeout=5000&socketTimeout=15000";
  }

  private String readServerVersion(Connection conn) {
    String sql = backups.isSqlite(conn) ? "SELECT sqlite_version()" : "SELECT VERSION()";
    try (Statement st = conn.createStatement();
        ResultSet rs = st.executeQuery(sql)) {
      return rs.next() ? rs.getString(1) : "";
    } catch (SQLException ignored) {
      try {
        return conn.getMetaData().getDatabaseProductVersion();
      } catch (SQLException e) {
        return "";
      }
    }
  }

  private String sanitizeSqlError(String raw) {
    if (raw == null || raw.isBlank()) {
      return "未知数据库错误";
    }
    return raw.length() > 260 ? raw.substring(0, 260) + "..." : raw;
  }

  private String escapePropertiesValue(String value) {
    return value.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r");
  }

  private void applyOwnerOnlyPermissions(Path path) {
    try {
      Files.setPosixFilePermissions(path, Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE));
    } catch (Exception ignored) {
      // Non-POSIX OS (Windows dev)
    }
  }
}
