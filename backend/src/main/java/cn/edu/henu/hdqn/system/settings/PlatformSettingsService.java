package cn.edu.henu.hdqn.system.settings;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.config.AppProperties;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.PasswordService;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditService;
import cn.edu.henu.hdqn.system.catalog.SystemCatalogRepository;
import cn.edu.henu.hdqn.system.dict.DictRepository;
import cn.edu.henu.hdqn.system.user.UserRepository;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlatformSettingsService {

  public static final String KEY_SETUP_COMPLETED = "setup_completed";
  public static final String KEY_SITE_NAME = "site_name";
  public static final String KEY_SITE_SHORT_NAME = "site_short_name";
  public static final String KEY_SITE_SUBTITLE = "site_subtitle";
  public static final String KEY_SITE_FOOTER = "site_footer";
  public static final String KEY_DEFAULT_THEME = "default_theme";
  public static final String KEY_SESSION_DAYS = "session_days";
  public static final String KEY_COOKIE_SECURE = "cookie_secure";
  public static final String KEY_SEMESTER_NAME = "semester_name";
  public static final String KEY_SEMESTER_START_DATE = "semester_start_date";
  public static final String KEY_SEMESTER_TOTAL_WEEKS = "semester_total_weeks";
  public static final String KEY_SEMESTER_REMINDER_ENABLED = "semester_reminder_enabled";
  public static final String KEY_SEMESTER_REMINDER_LEAD_DAYS = "semester_reminder_lead_days";

  private static final String DEFAULT_SITE_NAME = "河南大学青年融媒体中心";
  private static final String DEFAULT_SITE_SHORT_NAME = "河大青年";
  private static final String DEFAULT_SITE_SUBTITLE = "HENU YOUTH · MEDIA CENTER";
  private static final String DEFAULT_SITE_FOOTER = "© 河南大学青年融媒体中心 · 综合管理平台";
  private static final String DEFAULT_THEME = "system";

  private static final Set<String> VALID_THEMES = Set.of("light", "dark", "system");
  private static final Set<String> VALID_COOKIE_MODES = Set.of("auto", "always", "never");

  public record SetupStatusView(
      boolean setupRequired,
      String siteName,
      String siteShortName,
      String siteSubtitle,
      String siteFooter,
      String defaultTheme,
      List<SystemCatalogRepository.SystemInfoView> systems) {
  }

  public record SystemToggleInput(
      @NotBlank String code,
      boolean enabled) {
  }

  public record SiteSettingsView(
      String siteName,
      String siteShortName,
      String siteSubtitle,
      String siteFooter,
      String defaultTheme,
      int sessionDays,
      String cookieSecure,
      List<SystemCatalogRepository.SystemInfoView> systems) {
  }

  public record UpdateSiteSettingsInput(
      @NotBlank(message = "请填写平台名称") @Size(max = 64) String siteName,
      @NotBlank(message = "请填写平台简称") @Size(max = 32) String siteShortName,
      @Size(max = 80) String siteSubtitle,
      @Size(max = 120) String siteFooter,
      String defaultTheme,
      @Min(1) @Max(90) Integer sessionDays,
      String cookieSecure,
      List<SystemToggleInput> systems) {
  }

  public record SemesterStatusView(
      String semesterName,
      String startDate,
      int totalWeeks,
      String endDate,
      boolean reminderEnabled,
      int reminderLeadDays,
      String state,
      Integer currentWeek,
      String currentWeekLabel,
      String currentWeekRange,
      long daysRemaining,
      long daysUntilStart,
      boolean shouldRemind,
      String reminderMessage) {
  }

  public record UpdateSemesterInput(
      @NotBlank(message = "请填写学期名称") @Size(max = 64) String semesterName,
      @NotBlank(message = "请选择开学第一周周一日期") String startDate,
      @Min(1) @Max(30) int totalWeeks,
      boolean reminderEnabled,
      @Min(0) @Max(30) int reminderLeadDays) {
  }

  public record ToggleReminderInput(
      boolean enabled) {
  }

  public record SetupCompleteInput(
      @NotBlank(message = "请填写管理员用户名")
      @Pattern(regexp = "^[a-zA-Z0-9_.-]{3,32}$", message = "用户名需为 3~32 位字母、数字、下划线、点或短横线")
      String adminUsername,
      @NotBlank(message = "请填写管理员姓名") @Size(max = 40) String adminDisplayName,
      @NotBlank(message = "请填写管理员口令") @Size(min = 8, max = 128, message = "管理员口令至少 8 位")
      String adminPassword,
      @Size(max = 64) String siteName,
      @Size(max = 32) String siteShortName,
      @Size(max = 80) String siteSubtitle,
      @Size(max = 120) String siteFooter,
      String defaultTheme,
      @Min(1) @Max(90) Integer sessionDays,
      String cookieSecure,
      List<String> enabledSystems,
      Boolean seedDefaultDicts,
      Boolean createInitialIssue,
      @Size(max = 32) String initialWeekLabel,
      @Size(max = 40) String initialDateRange,
      @Size(max = 64) String semesterName,
      String semesterStartDate,
      @Min(1) @Max(30) Integer semesterTotalWeeks,
      Boolean semesterReminderEnabled) {
  }

  private final PlatformSettingsRepository repo;
  private final UserRepository users;
  private final DictRepository dicts;
  private final SystemCatalogRepository catalog;
  private final PasswordService passwords;
  private final AuditService audit;
  private final ClockService clock;
  private final AppProperties properties;
  private final JdbcTemplate jdbc;

  public PlatformSettingsService(
      PlatformSettingsRepository repo,
      UserRepository users,
      DictRepository dicts,
      SystemCatalogRepository catalog,
      PasswordService passwords,
      AuditService audit,
      ClockService clock,
      AppProperties properties,
      JdbcTemplate jdbc) {
    this.repo = repo;
    this.users = users;
    this.dicts = dicts;
    this.catalog = catalog;
    this.passwords = passwords;
    this.audit = audit;
    this.clock = clock;
    this.properties = properties;
    this.jdbc = jdbc;
  }

  public boolean isSetupRequired() {
    return users.countAll() == 0;
  }

  public SetupStatusView getPublicStatus() {
    Map<String, String> map = repo.findAll();
    return new SetupStatusView(
        isSetupRequired(),
        val(map, KEY_SITE_NAME, DEFAULT_SITE_NAME),
        val(map, KEY_SITE_SHORT_NAME, DEFAULT_SITE_SHORT_NAME),
        val(map, KEY_SITE_SUBTITLE, DEFAULT_SITE_SUBTITLE),
        val(map, KEY_SITE_FOOTER, DEFAULT_SITE_FOOTER),
        normalizeTheme(val(map, KEY_DEFAULT_THEME, DEFAULT_THEME)),
        catalog.listEnabled());
  }

  public SiteSettingsView getAdminSettings() {
    Map<String, String> map = repo.findAll();
    return new SiteSettingsView(
        val(map, KEY_SITE_NAME, DEFAULT_SITE_NAME),
        val(map, KEY_SITE_SHORT_NAME, DEFAULT_SITE_SHORT_NAME),
        val(map, KEY_SITE_SUBTITLE, DEFAULT_SITE_SUBTITLE),
        val(map, KEY_SITE_FOOTER, DEFAULT_SITE_FOOTER),
        normalizeTheme(val(map, KEY_DEFAULT_THEME, DEFAULT_THEME)),
        parseSessionDays(map.get(KEY_SESSION_DAYS)),
        normalizeCookieMode(val(map, KEY_COOKIE_SECURE, properties.getCookieSecure())),
        catalog.listAll());
  }

  @Transactional
  public SiteSettingsView updateAdminSettings(UpdateSiteSettingsInput input, AuthUser actor, String ip) {
    LocalDateTime now = clock.now();
    repo.upsert(KEY_SITE_NAME, input.siteName().trim(), now);
    repo.upsert(KEY_SITE_SHORT_NAME, input.siteShortName().trim(), now);
    repo.upsert(KEY_SITE_SUBTITLE, safeTrim(input.siteSubtitle(), DEFAULT_SITE_SUBTITLE), now);
    repo.upsert(KEY_SITE_FOOTER, safeTrim(input.siteFooter(), DEFAULT_SITE_FOOTER), now);
    repo.upsert(KEY_DEFAULT_THEME, normalizeTheme(input.defaultTheme()), now);
    if (input.sessionDays() != null) {
      int days = Math.max(1, Math.min(90, input.sessionDays()));
      repo.upsert(KEY_SESSION_DAYS, String.valueOf(days), now);
    }
    if (input.cookieSecure() != null && !input.cookieSecure().isBlank()) {
      repo.upsert(KEY_COOKIE_SECURE, normalizeCookieMode(input.cookieSecure()), now);
    }
    if (input.systems() != null) {
      for (SystemToggleInput toggle : input.systems()) {
        if (SystemRegistry.BUSINESS_SYSTEMS.contains(toggle.code()) && catalog.exists(toggle.code())) {
          catalog.setEnabled(toggle.code(), toggle.enabled());
        }
      }
    }
    SiteSettingsView updated = getAdminSettings();
    audit.log(SystemRegistry.ADMIN, "system", actor, "ops.settings_update", "platform_settings", null,
        "更新站点与安全设置：" + updated.siteName(), updated, ip);
    return updated;
  }

  @Transactional
  public synchronized AuthUser completeSetup(SetupCompleteInput input, String ip) {
    if (users.countAll() > 0) {
      throw ApiException.forbidden("平台已完成初始化，无法重复设置");
    }
    LocalDateTime now = clock.now();
    String siteName = safeTrim(input.siteName(), DEFAULT_SITE_NAME);
    String siteShortName = safeTrim(input.siteShortName(), DEFAULT_SITE_SHORT_NAME);
    String siteSubtitle = safeTrim(input.siteSubtitle(), DEFAULT_SITE_SUBTITLE);
    String siteFooter = safeTrim(input.siteFooter(), DEFAULT_SITE_FOOTER);
    String defaultTheme = normalizeTheme(input.defaultTheme());
    int sessionDays = input.sessionDays() == null ? Math.max(1, properties.getSessionDays())
        : Math.max(1, Math.min(90, input.sessionDays()));
    String cookieSecure = input.cookieSecure() == null || input.cookieSecure().isBlank()
        ? normalizeCookieMode(properties.getCookieSecure())
        : normalizeCookieMode(input.cookieSecure());

    repo.upsert(KEY_SITE_NAME, siteName, now);
    repo.upsert(KEY_SITE_SHORT_NAME, siteShortName, now);
    repo.upsert(KEY_SITE_SUBTITLE, siteSubtitle, now);
    repo.upsert(KEY_SITE_FOOTER, siteFooter, now);
    repo.upsert(KEY_DEFAULT_THEME, defaultTheme, now);
    repo.upsert(KEY_SESSION_DAYS, String.valueOf(sessionDays), now);
    repo.upsert(KEY_COOKIE_SECURE, cookieSecure, now);
    repo.upsert(KEY_SETUP_COMPLETED, "true", now);

    if (input.enabledSystems() != null && !input.enabledSystems().isEmpty()) {
      for (SystemCatalogRepository.SystemInfoView sys : catalog.listAll()) {
        catalog.setEnabled(sys.code(), input.enabledSystems().contains(sys.code()));
      }
    }

    if (Boolean.TRUE.equals(input.seedDefaultDicts()) || input.seedDefaultDicts() == null) {
      seedDefaultDicts(now);
    }

    LocalDate semStart = Texts.parseDate(input.semesterStartDate());
    if (semStart != null) {
      int totalWeeks = input.semesterTotalWeeks() == null ? 18 : Math.max(1, Math.min(30, input.semesterTotalWeeks()));
      boolean remEnabled = input.semesterReminderEnabled() == null || Boolean.TRUE.equals(input.semesterReminderEnabled());
      repo.upsert(KEY_SEMESTER_NAME, safeTrim(input.semesterName(), buildDefaultSemesterName(semStart)), now);
      repo.upsert(KEY_SEMESTER_START_DATE, semStart.toString(), now);
      repo.upsert(KEY_SEMESTER_TOTAL_WEEKS, String.valueOf(totalWeeks), now);
      repo.upsert(KEY_SEMESTER_REMINDER_ENABLED, String.valueOf(remEnabled), now);
      repo.upsert(KEY_SEMESTER_REMINDER_LEAD_DAYS, "7", now);
    }

    if (Boolean.TRUE.equals(input.createInitialIssue())) {
      SemesterStatusView semStatus = getSemesterStatus();
      String wLabel = safeTrim(input.initialWeekLabel(),
          semStatus.currentWeekLabel() != null && !semStatus.currentWeekLabel().isBlank()
              ? semStatus.currentWeekLabel() : "第1周");
      String dRange = safeTrim(input.initialDateRange(),
          semStatus.currentWeekRange() != null ? semStatus.currentWeekRange() : "");
      createInitialWeeklyIssue(wLabel, dRange, now);
    }

    String username = input.adminUsername().trim();
    String displayName = input.adminDisplayName().trim();
    long adminId = users.insert(username, displayName, passwords.encode(input.adminPassword()),
        true, null, null, true, Map.of(), now);

    AuthUser admin = users.findAuthById(adminId)
        .orElseThrow(() -> new IllegalStateException("初始化管理员写入失败"));

    audit.log(SystemRegistry.ADMIN, "system", admin, "setup.complete", "platform_settings", adminId,
        "完成首次网页初始化向导，创建总系统管理员 " + username, Map.of("siteName", siteName), ip);
    return admin;
  }

  public void seedDefaultDicts(LocalDateTime now) {
    seedIfEmpty("departments", List.of("运营中心", "综合中心", "内容中心", "视频中心", "视觉中心"), now);
    seedIfEmpty("planCategories", List.of("日常推送", "专题报道", "活动预告", "视频推送", "节气海报", "通知公告"), now);
    seedIfEmpty("categories", List.of("相机与镜头", "录音与灯光", "电脑设备", "投影影音", "网络与存储", "其他设备"), now);
    seedIfEmpty("locations", List.of("器材室A区", "器材室B区", "办公室", "演播室", "外出借用"), now);
    seedIfEmpty("committeeUnits", List.of("组织部", "科创部", "社团部", "宣传部", "办公室"), now);
    seedIfEmpty("colleges", List.of(
        "历史文化学院", "文学院", "商学院", "新闻与传播学院", "文化旅游学院", "外语学院",
        "体育学院", "武术学院", "音乐学院", "美术学院", "数学与统计学院", "物理与电子学院",
        "未来技术学院", "化学与分子科学学院", "新能源与智能制造学院", "柔性电子学院",
        "纳米科学与材料工程学院", "教育学部", "马克思主义学院", "法学院",
        "哲学与公共管理学院", "经济学院", "生命科学学院", "地理科学与工程学部",
        "计算机与信息工程学院", "软件学院", "人工智能学院", "土木建筑学院",
        "医学院", "护理与健康学院", "药学院", "口腔医学院",
        "国际教育学院", "欧亚国际学院", "迈阿密学院", "河南省时空大数据产业技术研究院"), now);
  }

  public void createInitialWeeklyIssue(String weekLabel, String dateRange, LocalDateTime now) {
    Long count = jdbc.queryForObject("SELECT COUNT(*) FROM weekly_issues", Long.class);
    if (count != null && count > 0) {
      return;
    }
    String wLabel = safeTrim(weekLabel, "第1周");
    String dRange = safeTrim(dateRange, "");
    String title = dRange.isEmpty()
        ? "团团周历丨" + wLabel + "活动预告"
        : "团团周历丨" + wLabel + "活动预告（" + dRange + "）";
    Timestamp ts = Timestamp.valueOf(now);
    jdbc.update("""
        INSERT INTO weekly_issues
          (week_label, date_range, title_preview, status, intro_text, outro_red, outro_dark, end_word, created_at, updated_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        wLabel,
        dRange.isEmpty() ? "待补充" : dRange,
        title,
        "collecting",
        "",
        "",
        "",
        "",
        ts,
        ts);
  }

  private void seedIfEmpty(String type, List<String> names, LocalDateTime now) {
    if (dicts.count(type) == 0) {
      for (String name : names) {
        dicts.insert(type, name, now);
      }
    }
  }

  public SemesterStatusView getSemesterStatus() {
    Map<String, String> map = repo.findAll();
    String name = val(map, KEY_SEMESTER_NAME, "");
    String startStr = val(map, KEY_SEMESTER_START_DATE, "");
    int totalWeeks = parseBoundedInt(map.get(KEY_SEMESTER_TOTAL_WEEKS), 18, 1, 30);
    boolean reminderEnabled = !"false".equalsIgnoreCase(val(map, KEY_SEMESTER_REMINDER_ENABLED, "true"));
    int leadDays = parseBoundedInt(map.get(KEY_SEMESTER_REMINDER_LEAD_DAYS), 7, 0, 30);

    LocalDate startDate = Texts.parseDate(startStr);
    if (startDate == null) {
      return new SemesterStatusView(
          name, "", totalWeeks, "", reminderEnabled, leadDays,
          "unconfigured", null, "", "", 0, 0,
          reminderEnabled,
          "尚未配置当前学期开学日期与总周数，请前往「系统设置与运维 → 学期校历与提醒」完成设置。");
    }

    LocalDate endDate = startDate.plusDays(totalWeeks * 7L - 1L);
    LocalDate today = clock.today();
    String displayName = name.isBlank() ? buildDefaultSemesterName(startDate) : name;

    if (today.isBefore(startDate)) {
      long until = ChronoUnit.DAYS.between(today, startDate);
      return new SemesterStatusView(
          displayName, startDate.toString(), totalWeeks, endDate.toString(),
          reminderEnabled, leadDays, "upcoming", null, "", "",
          ChronoUnit.DAYS.between(today, endDate), until,
          false, "");
    }

    if (today.isAfter(endDate)) {
      long diff = ChronoUnit.DAYS.between(today, endDate);
      long overdue = -diff;
      return new SemesterStatusView(
          displayName, startDate.toString(), totalWeeks, endDate.toString(),
          reminderEnabled, leadDays, "expired", null, "", "",
          diff, 0,
          reminderEnabled,
          "当前学期「" + displayName + "」（共 " + totalWeeks + " 周，已于 " + endDate + " 结束）已过期 "
              + overdue + " 天，请设置新学期的开学日期与周数。");
    }

    int week = (int) (ChronoUnit.DAYS.between(startDate, today) / 7L) + 1;
    LocalDate weekStart = startDate.plusDays((week - 1L) * 7L);
    LocalDate weekEnd = weekStart.plusDays(6L);
    String weekLabel = "第" + week + "周";
    String weekRange = weekStart.getMonthValue() + "." + weekStart.getDayOfMonth()
        + "—" + weekEnd.getMonthValue() + "." + weekEnd.getDayOfMonth();
    long daysRemaining = ChronoUnit.DAYS.between(today, endDate);
    boolean expiring = daysRemaining <= leadDays;

    return new SemesterStatusView(
        displayName, startDate.toString(), totalWeeks, endDate.toString(),
        reminderEnabled, leadDays,
        expiring ? "expiring" : "active",
        week, weekLabel, weekRange,
        daysRemaining, 0,
        expiring && reminderEnabled,
        expiring
            ? "当前学期「" + displayName + "」将于 " + daysRemaining + " 天后（" + endDate + "）结束，请提前配置新学期校历。"
            : "");
  }

  @Transactional
  public SemesterStatusView updateSemester(UpdateSemesterInput input, AuthUser actor, String ip) {
    LocalDate startDate = Texts.parseDate(input.startDate());
    if (startDate == null) {
      throw ApiException.badRequest("开学日期格式无效，请使用 YYYY-MM-DD");
    }
    LocalDateTime now = clock.now();
    String name = input.semesterName().trim();
    int totalWeeks = Math.max(1, Math.min(30, input.totalWeeks()));
    int leadDays = Math.max(0, Math.min(30, input.reminderLeadDays()));
    repo.upsert(KEY_SEMESTER_NAME, name, now);
    repo.upsert(KEY_SEMESTER_START_DATE, startDate.toString(), now);
    repo.upsert(KEY_SEMESTER_TOTAL_WEEKS, String.valueOf(totalWeeks), now);
    repo.upsert(KEY_SEMESTER_REMINDER_ENABLED, String.valueOf(input.reminderEnabled()), now);
    repo.upsert(KEY_SEMESTER_REMINDER_LEAD_DAYS, String.valueOf(leadDays), now);

    SemesterStatusView status = getSemesterStatus();
    audit.log(SystemRegistry.ADMIN, "system", actor, "ops.semester_update", "platform_settings", null,
        "更新学期校历：" + name + "（" + startDate + " 起，共 " + totalWeeks + " 周，提醒"
            + (input.reminderEnabled() ? "开启" : "关闭") + "）",
        status, ip);
    return status;
  }

  @Transactional
  public SemesterStatusView toggleSemesterReminder(boolean enabled, AuthUser actor, String ip) {
    repo.upsert(KEY_SEMESTER_REMINDER_ENABLED, String.valueOf(enabled), clock.now());
    SemesterStatusView status = getSemesterStatus();
    audit.log(SystemRegistry.ADMIN, "system", actor, "ops.semester_reminder_toggle", "platform_settings", null,
        (enabled ? "开启" : "关闭") + "学期到期提醒", Map.of("enabled", enabled), ip);
    return status;
  }

  private String buildDefaultSemesterName(LocalDate start) {
    int y = start.getYear();
    if (start.getMonthValue() >= 8) {
      return y + "-" + (y + 1) + "学年第一学期";
    }
    return (y - 1) + "-" + y + "学年第二学期";
  }

  private int parseBoundedInt(String raw, int fallback, int min, int max) {
    if (raw == null || raw.isBlank()) {
      return fallback;
    }
    try {
      return Math.max(min, Math.min(max, Integer.parseInt(raw.trim())));
    } catch (NumberFormatException ignored) {
      return fallback;
    }
  }

  private int parseSessionDays(String raw) {
    if (raw == null || raw.isBlank()) {
      return Math.max(1, properties.getSessionDays());
    }
    try {
      return Math.max(1, Math.min(90, Integer.parseInt(raw.trim())));
    } catch (NumberFormatException ignored) {
      return Math.max(1, properties.getSessionDays());
    }
  }

  private String normalizeTheme(String raw) {
    if (raw == null) {
      return DEFAULT_THEME;
    }
    String normalized = raw.trim().toLowerCase();
    return VALID_THEMES.contains(normalized) ? normalized : DEFAULT_THEME;
  }

  private String normalizeCookieMode(String raw) {
    if (raw == null) {
      return "auto";
    }
    String normalized = raw.trim().toLowerCase();
    return VALID_COOKIE_MODES.contains(normalized) ? normalized : "auto";
  }

  private String val(Map<String, String> map, String key, String fallback) {
    String v = map.get(key);
    return (v == null || v.isBlank()) ? fallback : v;
  }

  private String safeTrim(String raw, String fallback) {
    if (raw == null) {
      return fallback;
    }
    String trimmed = raw.trim();
    return trimmed.isEmpty() ? fallback : trimmed;
  }

  /**
   * 仅供 JDBC URL 安全提取，避免在正则处重复写。
   */
  public static String extractRegexGroup(java.util.regex.Pattern pattern, String input, int group, String fallback) {
    if (input == null) {
      return fallback;
    }
    Matcher matcher = pattern.matcher(input);
    return matcher.find() && matcher.group(group) != null ? matcher.group(group) : fallback;
  }
}
