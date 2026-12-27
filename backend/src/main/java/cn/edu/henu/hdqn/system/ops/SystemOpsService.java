package cn.edu.henu.hdqn.system.ops;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.config.AppProperties;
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
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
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

  private final DataSource dataSource;
  private final DatabaseBackupService backups;
  private final AppProperties properties;
  private final AuditService audit;
  private final ConfigurableApplicationContext context;

  public SystemOpsService(DataSource dataSource, DatabaseBackupService backups, AppProperties properties,
      AuditService audit, ConfigurableApplicationContext context) {
    this.dataSource = dataSource;
    this.backups = backups;
    this.properties = properties;
    this.audit = audit;
    this.context = context;
  }

  public Path overrideFile() {
    return backups.dataDir().resolve("db-override.properties");
  }

  public SystemOpsInfoView getInfo() {
    DbInfoView dbInfo = collectDbInfo();
    RuntimeInfoView runtimeInfo = collectRuntimeInfo();
    return new SystemOpsInfoView(dbInfo, runtimeInfo);
  }

  public DbTestResultView testConnection(DbConfigInput input) {
    String url = buildMysqlUrl(input);
    long t0 = System.currentTimeMillis();
    try (Connection conn = DriverManager.getConnection(url, input.username().trim(), input.password())) {
      long latency = System.currentTimeMillis() - t0;
      String version = readServerVersion(conn);
      boolean hasTables = backups.tableExists(conn, "users");
      long userCount = 0;
      if (hasTables) {
        try (Statement st = conn.createStatement();
            ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
          if (rs.next()) {
            userCount = rs.getLong(1);
          }
        }
      }
      String msg = hasTables
          ? "连接成功（目标库已存在表结构，含 " + userCount + " 个账号）"
          : "连接成功（目标库为空库，可直接初始化并迁移数据）";
      return new DbTestResultView(true, msg, version, latency, hasTables, userCount);
    } catch (SQLException e) {
      long latency = System.currentTimeMillis() - t0;
      return new DbTestResultView(false, "连接失败：" + sanitizeSqlError(e.getMessage()), "", latency, false, 0);
    }
  }

  public synchronized DbSwitchResultView switchDatabase(DbConfigInput input, AuthUser actor, String ip) {
    DbTestResultView test = testConnection(input);
    if (!test.reachable()) {
      throw ApiException.badRequest(test.message());
    }
    String url = buildMysqlUrl(input);
    long migratedRows = 0;

    if (input.migrateData()) {
      Flyway.configure()
          .dataSource(url, input.username().trim(), input.password())
          .locations("classpath:db/migration")
          .baselineOnMigrate(true)
          .load()
          .migrate();
      try (Connection source = dataSource.getConnection();
          Connection target = DriverManager.getConnection(url, input.username().trim(), input.password())) {
        migratedRows = backups.copyAllTables(source, target);
      } catch (SQLException e) {
        throw new IllegalStateException("迁移数据到目标数据库失败：" + sanitizeSqlError(e.getMessage()), e);
      }
    }

    Path file = overrideFile();
    try {
      Files.createDirectories(file.getParent());
      String content = "# 由 HDQN 平台总控台自动写入（切换数据库连接）\n"
          + "spring.datasource.url=" + escapePropertiesValue(url) + "\n"
          + "spring.datasource.username=" + escapePropertiesValue(input.username().trim()) + "\n"
          + "spring.datasource.password=" + escapePropertiesValue(input.password()) + "\n";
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
        "切换目标数据库至 " + input.host().trim() + ":" + input.port() + "/" + input.dbName().trim()
            + (input.migrateData() ? "（已迁移 " + migratedRows + " 条记录）" : "（未迁移数据）"),
        Map.of("host", input.host().trim(), "port", input.port(), "dbName", input.dbName().trim(),
            "migrateData", input.migrateData(), "migratedRows", migratedRows),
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

    if (dataSource instanceof HikariDataSource hikari) {
      String url = hikari.getJdbcUrl();
      username = hikari.getUsername() == null ? "" : hikari.getUsername();
      if (url != null && url.startsWith("jdbc:mysql://")) {
        host = PlatformSettingsService.extractRegexGroup(MYSQL_URL_PATTERN, url, 1, "127.0.0.1");
        port = PlatformSettingsService.extractRegexGroup(MYSQL_URL_PATTERN, url, 2, "3306");
        database = PlatformSettingsService.extractRegexGroup(MYSQL_URL_PATTERN, url, 3, "");
      } else if (url != null && url.startsWith("jdbc:h2:")) {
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
    try (Statement st = conn.createStatement();
        ResultSet rs = st.executeQuery("SELECT VERSION()")) {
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
