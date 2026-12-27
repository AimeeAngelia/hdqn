package cn.edu.henu.hdqn.weekly.issue;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WeeklyIssueService {

  public static final Set<String> VALID_STATUSES = Set.of("draft", "collecting", "reviewing", "published", "archived");

  private final WeeklyIssueRepository issues;
  private final AuditService audit;
  private final ClockService clock;

  public WeeklyIssueService(WeeklyIssueRepository issues, AuditService audit, ClockService clock) {
    this.issues = issues;
    this.audit = audit;
    this.clock = clock;
  }

  public List<WeeklyIssueDtos.IssueView> listAll() {
    return issues.listAll();
  }

  public WeeklyIssueDtos.IssueView findActive() {
    return issues.findActive();
  }

  public WeeklyIssueDtos.IssueView requireById(long id) {
    WeeklyIssueDtos.IssueView view = issues.findById(id);
    if (view == null) {
      throw ApiException.notFound("周历期次不存在");
    }
    return view;
  }

  @Transactional
  public WeeklyIssueDtos.IssueView create(WeeklyIssueDtos.IssueInput input, AuthUser user, String ip) {
    String weekLabel = Texts.clean(input.weekLabel(), 64);
    String dateRange = Texts.clean(input.dateRange(), 64);
    if (weekLabel == null || dateRange == null) {
      throw ApiException.badRequest("周次与日期范围必填");
    }
    String titlePreview = Texts.clean(input.titlePreview(), 200);
    if (titlePreview == null) {
      titlePreview = "团团周历丨" + weekLabel + "活动预告（" + dateRange + "）";
    }
    String status = normalizeStatus(input.status(), "collecting");
    LocalDateTime deadline = parseDateTime(input.submitDeadline());
    String intro = Texts.clean(input.introText(), 500);
    if (intro == null) {
      intro = "新的一周开启，精彩校园活动已为你备好，快快收藏这份「团团周历」，叫上小伙伴一起打卡吧！";
    }
    String outroRed = Texts.clean(input.outroRed(), 300);
    if (outroRed == null) {
      outroRed = "如有疑问，请联系对应活动负责人。";
    }
    String outroDark = Texts.clean(input.outroDark(), 300);
    if (outroDark == null) {
      outroDark = "更多校园资讯，敬请关注「河大青年」微信公众号。";
    }
    String endWord = Texts.clean(input.endWord(), 32);
    if (endWord == null) {
      endWord = "END";
    }

    long id = issues.insert(weekLabel, dateRange, titlePreview, status, deadline, intro, outroRed, outroDark,
        endWord, user.id(), clock.now());
    WeeklyIssueDtos.IssueView created = requireById(id);
    audit.log(SystemRegistry.WEEKLY, "weekly", user, "issue.create", "weekly_issue", id,
        "新建周历期次「" + weekLabel + "（" + dateRange + "）」",
        AuditService.snapshot("status", status, "titlePreview", titlePreview), ip);
    return created;
  }

  @Transactional
  public WeeklyIssueDtos.IssueView update(long id, WeeklyIssueDtos.IssueInput input, AuthUser user, String ip) {
    WeeklyIssueDtos.IssueView existing = requireById(id);
    String weekLabel = Texts.clean(input.weekLabel(), 64);
    String dateRange = Texts.clean(input.dateRange(), 64);
    if (weekLabel == null) {
      weekLabel = existing.weekLabel();
    }
    if (dateRange == null) {
      dateRange = existing.dateRange();
    }
    String titlePreview = Texts.clean(input.titlePreview(), 200);
    if (titlePreview == null) {
      titlePreview = "团团周历丨" + weekLabel + "活动预告（" + dateRange + "）";
    }
    LocalDateTime deadline = input.submitDeadline() == null
        ? existing.submitDeadline()
        : parseDateTime(input.submitDeadline());
    String intro = input.introText() == null ? existing.introText() : Texts.clean(input.introText(), 500);
    String outroRed = input.outroRed() == null ? existing.outroRed() : Texts.clean(input.outroRed(), 300);
    String outroDark = input.outroDark() == null ? existing.outroDark() : Texts.clean(input.outroDark(), 300);
    String endWord = input.endWord() == null ? existing.endWord() : Texts.clean(input.endWord(), 32);
    if (endWord == null) {
      endWord = "END";
    }

    issues.update(id, weekLabel, dateRange, titlePreview, deadline, intro, outroRed, outroDark, endWord, clock.now());
    audit.log(SystemRegistry.WEEKLY, "weekly", user, "issue.update", "weekly_issue", id,
        "更新周历期次「" + weekLabel + "（" + dateRange + "）」", null, ip);
    return requireById(id);
  }

  @Transactional
  public WeeklyIssueDtos.IssueView updateStatus(long id, String rawStatus, AuthUser user, String ip) {
    WeeklyIssueDtos.IssueView existing = requireById(id);
    String status = normalizeStatus(rawStatus, null);
    if (status == null) {
      throw ApiException.badRequest("不支持的期次状态：" + rawStatus);
    }
    issues.updateStatus(id, status, clock.now());
    audit.log(SystemRegistry.WEEKLY, "weekly", user, "issue.status", "weekly_issue", id,
        "变更期次「" + existing.weekLabel() + "」状态：" + existing.status() + " → " + status,
        AuditService.snapshot("from", existing.status(), "to", status), ip);
    return requireById(id);
  }

  @Transactional
  public void delete(long id, AuthUser user, String ip) {
    WeeklyIssueDtos.IssueView existing = requireById(id);
    issues.delete(id);
    audit.log(SystemRegistry.WEEKLY, "weekly", user, "issue.delete", "weekly_issue", id,
        "删除周历期次「" + existing.weekLabel() + "（" + existing.dateRange() + "）」", null, ip);
  }

  private String normalizeStatus(String raw, String defaultValue) {
    if (raw == null || raw.isBlank()) {
      return defaultValue;
    }
    String value = raw.trim().toLowerCase();
    return VALID_STATUSES.contains(value) ? value : defaultValue;
  }

  private LocalDateTime parseDateTime(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    String text = raw.trim().replace('T', ' ');
    try {
      if (text.length() == 10) {
        return LocalDate.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd")).atTime(23, 59, 59);
      }
      if (text.length() == 16) {
        return LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
      }
      return LocalDateTime.parse(text.substring(0, Math.min(19, text.length())),
          DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    } catch (DateTimeParseException error) {
      throw ApiException.badRequest("截止时间格式不正确，请使用 yyyy-MM-dd HH:mm");
    }
  }
}
