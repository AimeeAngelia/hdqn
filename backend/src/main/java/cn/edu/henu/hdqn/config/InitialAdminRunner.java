package cn.edu.henu.hdqn.config;

import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.security.PasswordService;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.catalog.SystemCatalogRepository;
import cn.edu.henu.hdqn.system.settings.PlatformSettingsService;
import cn.edu.henu.hdqn.system.user.UserRepository;
import java.time.LocalDateTime;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class InitialAdminRunner implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(InitialAdminRunner.class);

  private final SystemCatalogRepository catalog;
  private final UserRepository users;
  private final PlatformSettingsService settings;
  private final PasswordService passwords;
  private final AppProperties properties;
  private final ClockService clock;

  public InitialAdminRunner(SystemCatalogRepository catalog, UserRepository users,
      PlatformSettingsService settings, PasswordService passwords, AppProperties properties,
      ClockService clock) {
    this.catalog = catalog;
    this.users = users;
    this.settings = settings;
    this.passwords = passwords;
    this.properties = properties;
    this.clock = clock;
  }

  @Override
  public void run(ApplicationArguments args) {
    LocalDateTime now = clock.now();
    catalog.ensureSystem(SystemRegistry.LEDGER, "工作台账",
        "推文台账、发布计划月历、大型活动分工与生产统计", 1, now);
    catalog.ensureSystem(SystemRegistry.EQUIPMENT, "设备管家",
        "器材台账、借还审批、逾期督办与故障维修全生命周期管理", 2, now);
    catalog.ensureSystem(SystemRegistry.WEEKLY, "团团周历",
        "校院两级活动自主申报、审核统计与多条件 Excel 导出", 3, now);

    if (users.countAll() > 0) {
      return;
    }

    if (!properties.isAutoCreateAdmin()) {
      log.warn("检测到首次安装且尚未初始化管理员，请访问 /app/ 完成网页初始化向导！");
      return;
    }

    if (properties.isSeedDefaultDicts()) {
      settings.seedDefaultDicts(now);
    }

    String password = properties.getPassword();
    if (password == null || password.isBlank()) {
      password = "HdqnAdmin2026";
    }
    users.insert("admin", "总系统管理员", passwords.encode(password), true,
        null, null, true, Map.of(), now);
    log.warn("首次启动：已创建初始总系统管理员账号 admin（口令来自 APP_PASSWORD），请登录后立即修改口令！");

    settings.createInitialWeeklyIssue("第15周", "12.7—12.13", now);
    log.info("首次启动：已创建默认征集中周历期次「第15周（12.7—12.13）」");
  }
}
