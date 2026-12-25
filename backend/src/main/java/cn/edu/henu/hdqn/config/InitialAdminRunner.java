package cn.edu.henu.hdqn.config;

import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.security.PasswordService;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.catalog.SystemCatalogRepository;
import cn.edu.henu.hdqn.system.dict.DictRepository;
import cn.edu.henu.hdqn.system.user.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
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
  private final DictRepository dicts;
  private final PasswordService passwords;
  private final AppProperties properties;
  private final ClockService clock;

  public InitialAdminRunner(SystemCatalogRepository catalog, UserRepository users, DictRepository dicts,
      PasswordService passwords, AppProperties properties, ClockService clock) {
    this.catalog = catalog;
    this.users = users;
    this.dicts = dicts;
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

    if (properties.isSeedDefaultDicts()) {
      seedIfEmpty("departments", List.of("运营中心", "综合中心", "内容中心", "视频中心", "视觉中心"));
      seedIfEmpty("planCategories", List.of("日常推送", "专题报道", "活动预告", "视频推送", "节气海报", "通知公告"));
      seedIfEmpty("categories", List.of("相机与镜头", "录音与灯光", "电脑设备", "投影影音", "网络与存储", "其他设备"));
      seedIfEmpty("locations", List.of("器材室A区", "器材室B区", "办公室", "演播室", "外出借用"));
    }

    if (users.countAll() == 0) {
      String password = properties.getPassword();
      if (password == null || password.isBlank()) {
        password = "HdqnAdmin2026";
      }
      users.insert("admin", "总系统管理员", passwords.encode(password), true,
          null, null, true, Map.of(), now);
      log.warn("首次启动：已创建初始总系统管理员账号 admin（口令来自 APP_PASSWORD），请登录后立即修改口令！");
    }
  }

  private void seedIfEmpty(String type, List<String> names) {
    if (dicts.count(type) == 0) {
      LocalDateTime now = clock.now();
      for (String name : names) {
        dicts.insert(type, name, now);
      }
      log.info("首次启动：已初始化默认字典 {}（{} 项）", type, names.size());
    }
  }
}
