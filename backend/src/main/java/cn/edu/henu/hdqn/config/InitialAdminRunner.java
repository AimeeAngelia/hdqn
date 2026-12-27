package cn.edu.henu.hdqn.config;

import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.security.PasswordService;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.catalog.SystemCatalogRepository;
import cn.edu.henu.hdqn.system.dict.DictRepository;
import cn.edu.henu.hdqn.system.user.UserRepository;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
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
  private final JdbcTemplate jdbc;

  public InitialAdminRunner(SystemCatalogRepository catalog, UserRepository users, DictRepository dicts,
      PasswordService passwords, AppProperties properties, ClockService clock, JdbcTemplate jdbc) {
    this.catalog = catalog;
    this.users = users;
    this.dicts = dicts;
    this.passwords = passwords;
    this.properties = properties;
    this.clock = clock;
    this.jdbc = jdbc;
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

    if (properties.isSeedDefaultDicts()) {
      seedIfEmpty("departments", List.of("运营中心", "综合中心", "内容中心", "视频中心", "视觉中心"));
      seedIfEmpty("planCategories", List.of("日常推送", "专题报道", "活动预告", "视频推送", "节气海报", "通知公告"));
      seedIfEmpty("categories", List.of("相机与镜头", "录音与灯光", "电脑设备", "投影影音", "网络与存储", "其他设备"));
      seedIfEmpty("locations", List.of("器材室A区", "器材室B区", "办公室", "演播室", "外出借用"));
      seedIfEmpty("committeeUnits", List.of("组织部", "科创部", "社团部", "宣传部", "办公室"));
      seedIfEmpty("colleges", List.of(
          "历史文化学院", "文学院", "商学院", "新闻与传播学院", "文化旅游学院", "外语学院",
          "体育学院", "武术学院", "音乐学院", "美术学院", "数学与统计学院", "物理与电子学院",
          "未来技术学院", "化学与分子科学学院", "新能源与智能制造学院", "柔性电子学院",
          "纳米科学与材料工程学院", "教育学部", "马克思主义学院", "法学院",
          "哲学与公共管理学院", "经济学院", "生命科学学院", "地理科学与工程学部",
          "计算机与信息工程学院", "软件学院", "人工智能学院", "土木建筑学院",
          "医学院", "护理与健康学院", "药学院", "口腔医学院",
          "国际教育学院", "欧亚国际学院", "迈阿密学院", "河南省时空大数据产业技术研究院"));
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

    Long issueCount = jdbc.queryForObject("SELECT COUNT(*) FROM weekly_issues", Long.class);
    if (issueCount == null || issueCount == 0) {
      Timestamp ts = Timestamp.valueOf(now);
      jdbc.update("""
          INSERT INTO weekly_issues
            (week_label, date_range, title_preview, status, intro_text, outro_red, outro_dark, end_word, created_at, updated_at)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
          """,
          "第15周",
          "12.7—12.13",
          "团团周历丨第15周活动预告（12.7—12.13）",
          "collecting",
          "新的一周开启，精彩校园活动已为你备好，快快收藏这份「团团周历」，叫上小伙伴一起打卡吧！",
          "如有疑问，请联系对应活动负责人。",
          "更多校园资讯，敬请关注「河大青年」微信公众号。",
          "END",
          ts,
          ts);
      log.info("首次启动：已创建默认征集中周历期次「第15周（12.7—12.13）」");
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
