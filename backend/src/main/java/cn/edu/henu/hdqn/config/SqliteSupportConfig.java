package cn.edu.henu.hdqn.config;

import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * SQLite 兼容配置：
 * 1. 自动创建数据库父目录，设置单连接池、WAL 模式、外键约束与文本日期格式；
 * 2. 拦截 prepareStatement(sql, String[]) 转为 RETURN_GENERATED_KEYS，保持全站仓储代码方言无关；
 * 3. 当 JDBC URL 为 jdbc:sqlite:* 时将 Flyway 迁移目录切换至 classpath:db/migration-sqlite。
 */
@Configuration
public class SqliteSupportConfig {

  private static final Logger log = LoggerFactory.getLogger(SqliteSupportConfig.class);

  public static HikariDataSource unwrapHikari(DataSource dataSource) {
    DataSource current = dataSource;
    while (current instanceof DelegatingDataSource delegating) {
      current = delegating.getTargetDataSource();
    }
    return current instanceof HikariDataSource hikari ? hikari : null;
  }

  public static boolean isSqliteUrl(String jdbcUrl) {
    return jdbcUrl != null && jdbcUrl.toLowerCase().startsWith("jdbc:sqlite:");
  }

  public static String extractSqliteFilePath(String jdbcUrl) {
    if (!isSqliteUrl(jdbcUrl)) {
      return "";
    }
    String raw = jdbcUrl.substring("jdbc:sqlite:".length());
    int q = raw.indexOf('?');
    return q >= 0 ? raw.substring(0, q) : raw;
  }

  @Bean
  public static BeanPostProcessor sqliteDataSourcePostProcessor() {
    return new BeanPostProcessor() {
      @Override
      public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (!(bean instanceof HikariDataSource hikari)) {
          return bean;
        }
        String url = hikari.getJdbcUrl();
        if (!isSqliteUrl(url)) {
          return bean;
        }
        ensureSqliteParentDir(url);
        if (hikari.getDriverClassName() == null || hikari.getDriverClassName().isBlank()) {
          hikari.setDriverClassName("org.sqlite.JDBC");
        }
        hikari.setMaximumPoolSize(1);
        hikari.setMinimumIdle(1);
        hikari.addDataSourceProperty("date_string_format", "yyyy-MM-dd HH:mm:ss");
        hikari.addDataSourceProperty("date_class", "text");
        hikari.setConnectionInitSql(
            "PRAGMA foreign_keys = ON; PRAGMA journal_mode = WAL; PRAGMA synchronous = NORMAL; PRAGMA busy_timeout = 5000;");
        log.info("已启用 SQLite 运行模式（WAL + 外键约束 + 单写连接池）：{}", url);
        return new SqliteCompatDataSource(hikari);
      }
    };
  }

  @Bean
  public FlywayConfigurationCustomizer sqliteFlywayCustomizer(DataSource dataSource) {
    return config -> {
      HikariDataSource hikari = unwrapHikari(dataSource);
      if (hikari != null && isSqliteUrl(hikari.getJdbcUrl())) {
        config.locations("classpath:db/migration-sqlite");
        log.info("Flyway 已切换至 SQLite 迁移目录：classpath:db/migration-sqlite");
      }
    };
  }

  private static void ensureSqliteParentDir(String jdbcUrl) {
    String pathStr = extractSqliteFilePath(jdbcUrl);
    if (pathStr.isBlank() || ":memory:".equals(pathStr) || pathStr.startsWith("file::memory:")) {
      return;
    }
    try {
      Path parent = Paths.get(pathStr).toAbsolutePath().normalize().getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
    } catch (IOException e) {
      log.warn("创建 SQLite 数据库目录失败 ({}): {}", pathStr, e.getMessage());
    }
  }

  private static final class SqliteCompatDataSource extends DelegatingDataSource {

    SqliteCompatDataSource(DataSource targetDataSource) {
      super(targetDataSource);
    }

    @Override
    public Connection getConnection() throws SQLException {
      return wrap(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
      return wrap(super.getConnection(username, password));
    }

    private Connection wrap(Connection target) {
      return (Connection) Proxy.newProxyInstance(
          Connection.class.getClassLoader(),
          new Class<?>[]{Connection.class},
          (proxy, method, args) -> {
            if ("prepareStatement".equals(method.getName())
                && args != null && args.length == 2
                && args[0] instanceof String sql
                && args[1] instanceof String[]) {
              return target.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            }
            if ("unwrap".equals(method.getName())
                && args != null && args.length == 1
                && args[0] instanceof Class<?> iface) {
              if (iface.isInstance(target)) {
                return target;
              }
            }
            try {
              return method.invoke(target, args);
            } catch (InvocationTargetException e) {
              throw e.getCause();
            }
          });
    }
  }
}
