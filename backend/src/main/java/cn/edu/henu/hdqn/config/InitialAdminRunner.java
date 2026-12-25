package cn.edu.henu.hdqn.config;

import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.security.PasswordService;
import cn.edu.henu.hdqn.system.dict.DictRepository;
import cn.edu.henu.hdqn.system.user.UserRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class InitialAdminRunner implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(InitialAdminRunner.class);

  private final UserRepository users;
  private final DictRepository dicts;
  private final PasswordService passwords;
  private final AppProperties properties;
  private final ClockService clock;

  public InitialAdminRunner(UserRepository users, DictRepository dicts, PasswordService passwords,
      AppProperties properties, ClockService clock) {
    this.users = users;
    this.dicts = dicts;
    this.passwords = passwords;
    this.properties = properties;
    this.clock = clock;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (properties.isSeedDefaultDicts()) {
      seedIfEmpty("departments", List.of("运营中心", "综合中心", "内容中心", "视频中心", "视觉中心"));
      seedIfEmpty("categories", List.of("相机与镜头", "录音与灯光", "电脑设备", "投影影音", "网络与存储", "其他设备"));
      seedIfEmpty("locations", List.of("器材室A区", "器材室B区", "办公室", "演播室", "外出借用"));
    }

    if (users.countAll() == 0) {
      String password = properties.getPassword();
      if (password == null || password.isBlank()) {
        password = "HdqnAdmin2026";
      }
      users.insert("admin", "系统管理员", passwords.encode(password), "admin", null, null, true, clock.now());
      log.warn("首次启动：已创建初始管理员账号 admin（口令来自 APP_PASSWORD），请登录后立即修改口令！");
    }
  }

  private void seedIfEmpty(String type, List<String> names) {
    if (dicts.count(type) == 0) {
      for (String name : names) {
        dicts.insert(type, name, clock.now());
      }
      log.info("首次启动：已初始化默认字典 {}（{} 项）", type, names.size());
    }
  }
}
