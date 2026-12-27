package cn.edu.henu.hdqn.weekly.activity;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.common.PageResponse;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditService;
import cn.edu.henu.hdqn.system.dict.DictRepository;
import cn.edu.henu.hdqn.weekly.file.WeeklyFileRepository;
import cn.edu.henu.hdqn.weekly.issue.WeeklyIssueDtos;
import cn.edu.henu.hdqn.weekly.issue.WeeklyIssueService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WeeklyActivityService {

  private static final Set<String> SIGNUP_MODES = Set.of("none", "required", "ticket");
  private static final Set<String> ORIENTATIONS = Set.of("landscape", "portrait", "photo");

  private final WeeklyActivityRepository activities;
  private final WeeklyIssueService issues;
  private final WeeklyFileRepository files;
  private final DictRepository dicts;
  private final AuditService audit;
  private final ClockService clock;
  private final ObjectMapper mapper;

  public WeeklyActivityService(
      WeeklyActivityRepository activities,
      WeeklyIssueService issues,
      WeeklyFileRepository files,
      DictRepository dicts,
      AuditService audit,
      ClockService clock,
      ObjectMapper mapper) {
    this.activities = activities;
    this.issues = issues;
    this.files = files;
    this.dicts = dicts;
    this.audit = audit;
    this.clock = clock;
    this.mapper = mapper;
  }

  public PageResponse<WeeklyActivityDtos.ActivityView> list(
      Long issueId,
      String level,
      Long unitId,
      String status,
      String campus,
      String keyword,
      boolean mineOnly,
      int page,
      int pageSize,
      AuthUser user) {
    int safePage = Math.max(1, page);
    int safeSize = Math.min(200, Math.max(1, pageSize));
    boolean reviewer = user.canReviewWeekly();
    Long ownerFilter = (!reviewer || mineOnly) ? user.id() : null;
    String levelFilter = level;
    if (!reviewer) {
      levelFilter = user.isWeeklyCollegeReporter() ? "college" : "school";
    }
    WeeklyActivityRepository.QueryFilter filter = new WeeklyActivityRepository.QueryFilter(
        issueId, levelFilter, unitId, status, campus, keyword, ownerFilter, safePage, safeSize);
    long total = activities.count(filter);
    List<WeeklyActivityDtos.ActivityView> items = activities.list(filter);
    return new PageResponse<>(items, total, safePage, safeSize);
  }

  public List<WeeklyActivityDtos.ActivityView> queryForExport(
      WeeklyActivityDtos.ExportQueryInput input, AuthUser user) {
    WeeklyActivityDtos.ExportQueryInput safe = input == null
        ? new WeeklyActivityDtos.ExportQueryInput(
            null, null, null, null, null, null, null, null, null, null, null, null, null, null, null)
        : input;

    boolean reviewer = user.canReviewWeekly();
    Long ownerFilter = reviewer ? null : user.id();
    List<String> levels;
    if (!reviewer) {
      levels = List.of(user.isWeeklyCollegeReporter() ? "college" : "school");
    } else {
      levels = normalizeAllowedStrings(safe.levels(), Set.of("school", "college"));
    }

    List<String> statuses = normalizeAllowedStrings(safe.statuses(), Set.of("draft", "pending", "approved", "rejected"));
    List<String> signupModes = normalizeAllowedStrings(safe.signupModes(), SIGNUP_MODES);
    List<String> campuses = cleanStringList(safe.campuses());
    List<String> unitNames = cleanStringList(safe.unitNames());
    List<Long> issueIds = safe.issueIds() == null ? List.of()
        : safe.issueIds().stream().filter(i -> i != null && i > 0).distinct().toList();
    List<Long> unitIds = safe.unitIds() == null ? List.of()
        : safe.unitIds().stream().filter(i -> i != null && i > 0).distinct().toList();

    LocalDate dateFrom = Texts.parseDate(safe.dateFrom());
    LocalDate dateTo = Texts.parseDate(safe.dateTo());
    String sortBy = safe.sortBy() == null ? "date_asc" : safe.sortBy().trim().toLowerCase();

    WeeklyActivityRepository.ExportFilter filter = new WeeklyActivityRepository.ExportFilter(
        issueIds,
        levels,
        unitIds,
        unitNames,
        statuses,
        campuses,
        Boolean.TRUE.equals(safe.campusMatchAll()),
        dateFrom,
        dateTo,
        signupModes,
        safe.hasSpeaker(),
        safe.hasPoster(),
        Texts.clean(safe.audienceKeyword(), 64),
        Texts.clean(safe.keyword(), 100),
        ownerFilter,
        sortBy);
    return activities.listForExport(filter);
  }

  private List<String> normalizeAllowedStrings(List<String> raw, Set<String> allowed) {
    if (raw == null || raw.isEmpty()) {
      return List.of();
    }
    return raw.stream()
        .filter(s -> s != null && !s.isBlank())
        .map(s -> s.trim().toLowerCase())
        .filter(allowed::contains)
        .distinct()
        .toList();
  }

  private List<String> cleanStringList(List<String> raw) {
    if (raw == null || raw.isEmpty()) {
      return List.of();
    }
    return raw.stream()
        .map(s -> Texts.clean(s, 64))
        .filter(s -> s != null && !s.isBlank())
        .distinct()
        .toList();
  }

  public WeeklyActivityDtos.ActivityView getById(long id, AuthUser user) {
    WeeklyActivityDtos.ActivityView view = requireById(id);
    if (!user.canReviewWeekly() && view.ownerId() != user.id()) {
      throw ApiException.forbidden("无权查看其他单位填报的活动");
    }
    return view;
  }

  @Transactional
  public WeeklyActivityDtos.ActivityView create(WeeklyActivityDtos.ActivityInput input, AuthUser user, String ip) {
    WeeklyIssueDtos.IssueView issue = resolveTargetIssue(input.issueId());
    if (!user.canReviewWeekly() && !"collecting".equals(issue.status())) {
      throw ApiException.forbidden("当前周历期次不在征集中，暂无法新增填报");
    }
    String level = resolveAndCheckLevel(input.level(), user);
    boolean isDraft = Boolean.TRUE.equals(input.saveAsDraft());
    String initialStatus = isDraft ? "draft" : (user.canReviewWeekly() ? "approved" : "pending");

    WeeklyActivityRepository.StoredRow row = buildValidatedRow(
        issue.id(), level, input, initialStatus,
        activities.nextSortOrder(issue.id(), level), user.id(), isDraft);

    long id = activities.insert(row, clock.now());
    WeeklyActivityDtos.ActivityView created = requireById(id);
    audit.log(SystemRegistry.WEEKLY, "weekly", user, "activity.create", "weekly_activity", id,
        "新增" + ("school".equals(level) ? "校级" : "院级") + "活动「" + row.title() + "」（" + row.unitName() + "）",
        AuditService.snapshot("issueId", issue.id(), "level", level, "status", initialStatus), ip);
    return created;
  }

  @Transactional
  public WeeklyActivityDtos.ActivityView update(long id, WeeklyActivityDtos.ActivityInput input, AuthUser user, String ip) {
    WeeklyActivityDtos.ActivityView existing = requireById(id);
    boolean reviewer = user.canReviewWeekly();

    if (!reviewer) {
      if (existing.ownerId() != user.id()) {
        throw ApiException.forbidden("仅可修改本人填报的活动");
      }
      if ("approved".equals(existing.status())) {
        throw ApiException.forbidden("该活动已审核通过并锁定，如需修改请联系周历管理员");
      }
      WeeklyIssueDtos.IssueView issue = issues.requireById(existing.issueId());
      if (!"collecting".equals(issue.status())) {
        throw ApiException.forbidden("所属期次已截止征集，无法再修改");
      }
    }

    long targetIssueId = reviewer && input.issueId() != null ? input.issueId() : existing.issueId();
    issues.requireById(targetIssueId);
    String level = resolveAndCheckLevel(input.level() == null ? existing.level() : input.level(), user);
    boolean isDraft = Boolean.TRUE.equals(input.saveAsDraft());

    String nextStatus;
    boolean clearReview = false;
    if (reviewer) {
      nextStatus = isDraft ? "draft" : existing.status();
    } else {
      if (isDraft) {
        nextStatus = "draft";
      } else {
        nextStatus = "pending";
        if ("rejected".equals(existing.status())) {
          clearReview = true;
        }
      }
    }

    WeeklyActivityRepository.StoredRow row = buildValidatedRow(
        targetIssueId, level, input, nextStatus, existing.sortOrder(), existing.ownerId(), isDraft);

    activities.update(id, row, clearReview, clock.now());
    audit.log(SystemRegistry.WEEKLY, "weekly", user, "activity.update", "weekly_activity", id,
        "修改活动「" + row.title() + "」（" + row.unitName() + "）",
        AuditService.snapshot("status", nextStatus, "resubmitted", clearReview), ip);
    return requireById(id);
  }

  @Transactional
  public void delete(long id, AuthUser user, String ip) {
    WeeklyActivityDtos.ActivityView existing = requireById(id);
    if (!user.canReviewWeekly()) {
      if (existing.ownerId() != user.id()) {
        throw ApiException.forbidden("仅可删除本人填报的活动");
      }
      if ("approved".equals(existing.status())) {
        throw ApiException.forbidden("已通过审核的活动不可自行删除，请联系周历管理员");
      }
    }
    activities.delete(id);
    audit.log(SystemRegistry.WEEKLY, "weekly", user, "activity.delete", "weekly_activity", id,
        "删除活动「" + existing.title() + "」（" + existing.unitName() + "）", null, ip);
  }

  @Transactional
  public WeeklyActivityDtos.ActivityView review(long id, WeeklyActivityDtos.ReviewInput input, AuthUser user, String ip) {
    WeeklyActivityDtos.ActivityView existing = requireById(id);
    String action = input == null || input.action() == null ? "" : input.action().trim().toLowerCase();
    String comment = Texts.clean(input == null ? null : input.reviewComment(), 300);
    String status;
    String actionText;
    if ("approve".equals(action)) {
      status = "approved";
      actionText = "通过";
    } else if ("reject".equals(action)) {
      if (comment == null) {
        throw ApiException.badRequest("驳回时请填写修改意见");
      }
      status = "rejected";
      actionText = "驳回";
    } else {
      throw ApiException.badRequest("审核动作仅支持 approve 或 reject");
    }

    activities.updateReview(id, status, comment, user.id(), clock.now());
    audit.log(SystemRegistry.WEEKLY, "weekly", user, "activity.review", "weekly_activity", id,
        actionText + "活动「" + existing.title() + "」" + (comment == null ? "" : "：" + comment),
        AuditService.snapshot("status", status, "reviewComment", comment), ip);
    return requireById(id);
  }

  @Transactional
  public void reorder(WeeklyActivityDtos.ReorderInput input, AuthUser user, String ip) {
    if (input == null || input.orderedIds() == null || input.orderedIds().isEmpty()) {
      throw ApiException.badRequest("排序列表不能为空");
    }
    issues.requireById(input.issueId());
    LocalDateTime now = clock.now();
    int order = 1;
    for (Long id : input.orderedIds()) {
      if (id != null && id > 0) {
        activities.updateSortOrder(input.issueId(), id, order++, now);
      }
    }
    audit.log(SystemRegistry.WEEKLY, "weekly", user, "activity.reorder", "weekly_issue", input.issueId(),
        "调整期次 #" + input.issueId() + " 活动排版顺序（" + input.orderedIds().size() + " 条）", null, ip);
  }

  @Transactional
  public WeeklyActivityDtos.BatchImportResult batchImport(
      WeeklyActivityDtos.BatchImportInput input, AuthUser user, String ip) {
    if (input == null || input.items() == null || input.items().isEmpty()) {
      throw ApiException.badRequest("导入数据不能为空");
    }
    WeeklyIssueDtos.IssueView issue = issues.requireById(input.issueId());
    int inserted = 0;
    int skipped = 0;
    List<String> errors = new ArrayList<>();
    LocalDateTime now = clock.now();

    for (int idx = 0; idx < input.items().size(); idx++) {
      WeeklyActivityDtos.ActivityInput item = input.items().get(idx);
      try {
        String level = resolveAndCheckLevel(item.level(), user);
        int sortOrder = activities.nextSortOrder(issue.id(), level);
        WeeklyActivityRepository.StoredRow row = buildValidatedRow(
            issue.id(), level, item, "approved", sortOrder, user.id(), true);
        activities.insert(row, now);
        inserted++;
      } catch (Exception error) {
        skipped++;
        errors.add("第 " + (idx + 1) + " 行：" + error.getMessage());
      }
    }
    audit.log(SystemRegistry.WEEKLY, "weekly", user, "activity.import", "weekly_issue", issue.id(),
        "批量导入周历活动：成功 " + inserted + " 条，跳过 " + skipped + " 条",
        AuditService.snapshot("inserted", inserted, "skipped", skipped), ip);
    return new WeeklyActivityDtos.BatchImportResult(inserted, skipped, errors);
  }

  private WeeklyActivityDtos.ActivityView requireById(long id) {
    WeeklyActivityDtos.ActivityView view = activities.findById(id);
    if (view == null) {
      throw ApiException.notFound("周历活动不存在");
    }
    return view;
  }

  private WeeklyIssueDtos.IssueView resolveTargetIssue(Long issueId) {
    if (issueId != null) {
      return issues.requireById(issueId);
    }
    WeeklyIssueDtos.IssueView active = issues.findActive();
    if (active == null) {
      throw ApiException.badRequest("当前暂无可用周历期次，请联系管理员创建");
    }
    return active;
  }

  private String resolveAndCheckLevel(String rawLevel, AuthUser user) {
    if (user.isWeeklyDeptReporter()) {
      if (rawLevel != null && !rawLevel.isBlank() && !"school".equalsIgnoreCase(rawLevel.trim())) {
        throw ApiException.forbidden("校级部门填报员仅可填报校级活动");
      }
      return "school";
    }
    if (user.isWeeklyCollegeReporter()) {
      if (rawLevel != null && !rawLevel.isBlank() && !"college".equalsIgnoreCase(rawLevel.trim())) {
        throw ApiException.forbidden("院级学院填报员仅可填报院级活动");
      }
      return "college";
    }
    String level = rawLevel == null || rawLevel.isBlank() ? "school" : rawLevel.trim().toLowerCase();
    if (!"school".equals(level) && !"college".equals(level)) {
      throw ApiException.badRequest("活动层级仅支持 school（校级）或 college（院级）");
    }
    return level;
  }

  private WeeklyActivityRepository.StoredRow buildValidatedRow(
      long issueId,
      String level,
      WeeklyActivityDtos.ActivityInput input,
      String status,
      int sortOrder,
      long ownerId,
      boolean relaxed) {

    String dictType = "school".equals(level) ? "committeeunits" : "colleges";
    Long unitId = input.unitId();
    String unitName = Texts.clean(input.unitName(), 64);
    if (unitId != null) {
      DictRepository.DictItem dictItem = dicts.findById(dictType, unitId);
      if (dictItem != null) {
        unitName = dictItem.name();
      } else {
        unitId = null;
      }
    }
    if (unitName == null) {
      throw ApiException.badRequest("school".equals(level) ? "请选择报送部门" : "请选择报送学院（部）");
    }

    String rawTitle = Texts.clean(input.title(), 200);
    String title = stripOuterBookMarks(rawTitle);
    if (title == null || title.isBlank()) {
      throw ApiException.badRequest("请填写活动名称");
    }

    String theme = Texts.clean(input.theme(), 300);
    if (!relaxed && theme == null) {
      throw ApiException.badRequest("请填写活动主题（一句话概括）");
    }
    if (theme == null) {
      theme = title;
    }

    LocalDate activityDate = Texts.parseDate(input.activityDate());
    if (activityDate == null) {
      if (relaxed) {
        activityDate = LocalDate.now();
      } else {
        throw ApiException.badRequest("请选择正确的活动开始日期");
      }
    }
    LocalDate endDate = Texts.parseDate(input.endDate());
    if (endDate != null && endDate.isBefore(activityDate)) {
      throw ApiException.badRequest("结束日期不能早于开始日期");
    }

    String startTime = Texts.clean(input.startTime(), 16);
    if (!relaxed && startTime == null) {
      throw ApiException.badRequest("请填写活动开始时间（例如 19:00）");
    }
    if (startTime == null) {
      startTime = "09:00";
    }
    String endTime = Texts.clean(input.endTime(), 16);
    String timeNote = Texts.clean(input.timeNote(), 200);

    String campuses = joinDistinct(input.campuses(), 200);
    if (!relaxed && campuses.isEmpty()) {
      throw ApiException.badRequest("请至少选择一个活动校区或线上");
    }
    if (campuses.isEmpty()) {
      campuses = "明伦校区";
    }

    String locationDetail = Texts.clean(input.locationDetail(), 300);
    if (!relaxed && locationDetail == null) {
      throw ApiException.badRequest("请填写详细活动地点");
    }
    if (locationDetail == null) {
      locationDetail = "待定";
    }

    String hostUnit = Texts.clean(input.hostUnit(), 200);
    if (!relaxed && hostUnit == null) {
      throw ApiException.badRequest("请填写主办单位");
    }
    if (hostUnit == null) {
      hostUnit = unitName;
    }

    String organizerUnit = Texts.clean(input.organizerUnit(), 200);
    if (!relaxed && organizerUnit == null) {
      throw ApiException.badRequest("请填写承办单位");
    }
    if (organizerUnit == null) {
      organizerUnit = unitName;
    }
    String coOrganizerUnit = Texts.clean(input.coOrganizerUnit(), 200);

    String highlights = Texts.clean(input.highlights(), 500);
    if (!relaxed && highlights == null) {
      throw ApiException.badRequest("请填写活动看点");
    }
    if (highlights == null) {
      highlights = "";
    }

    boolean hasSpeaker = Boolean.TRUE.equals(input.hasSpeaker());
    List<WeeklyActivityDtos.SpeakerItem> cleanedSpeakers = cleanSpeakers(input.speakers());
    if (!relaxed && hasSpeaker && cleanedSpeakers.isEmpty()) {
      throw ApiException.badRequest("开启主讲人/嘉宾后，请至少填写一位嘉宾姓名");
    }
    String speakersJson = toJson(hasSpeaker ? cleanedSpeakers : List.of());

    String audienceTags = joinDistinct(input.audienceTags(), 200);
    if (!relaxed && audienceTags.isEmpty()) {
      throw ApiException.badRequest("请选择参与对象");
    }
    if (audienceTags.isEmpty()) {
      audienceTags = "全校师生";
    }
    String audienceDetail = Texts.clean(input.audienceDetail(), 200);

    String signupMode = input.signupMode() == null ? "none" : input.signupMode().trim().toLowerCase();
    if (!SIGNUP_MODES.contains(signupMode)) {
      signupMode = "none";
    }
    String signupChannel = Texts.clean(input.signupChannel(), 200);
    String signupDeadline = Texts.clean(input.signupDeadline(), 64);
    if (!relaxed && "required".equals(signupMode) && signupChannel == null) {
      throw ApiException.badRequest("需要报名时，请填写报名渠道");
    }
    Long signupQrFileId = input.signupQrFileId();
    if (signupQrFileId != null && files.findById(signupQrFileId) == null) {
      throw ApiException.badRequest("所选报名二维码图片不存在，请重新上传");
    }

    List<WeeklyActivityDtos.PosterItem> cleanedPosters = cleanPosters(input.posters());
    String postersJson = toJson(cleanedPosters);

    String contactName = Texts.clean(input.contactName(), 64);
    String contactPhone = Texts.clean(input.contactPhone(), 64);
    if (!relaxed && (contactName == null || contactPhone == null)) {
      throw ApiException.badRequest("请填写联系人姓名与联系电话");
    }
    if (contactName == null) {
      contactName = "-";
    }
    if (contactPhone == null) {
      contactPhone = "-";
    }

    return new WeeklyActivityRepository.StoredRow(
        issueId,
        level,
        unitId,
        unitName,
        Texts.clean(input.jointUnits(), 200),
        title,
        theme,
        activityDate,
        endDate,
        startTime,
        endTime,
        timeNote,
        campuses,
        locationDetail,
        hostUnit,
        organizerUnit,
        coOrganizerUnit,
        highlights,
        hasSpeaker,
        speakersJson,
        audienceTags,
        audienceDetail,
        signupMode,
        signupChannel,
        signupDeadline,
        signupQrFileId,
        postersJson,
        contactName,
        contactPhone,
        Texts.clean(input.extraNote(), 500),
        status,
        sortOrder,
        ownerId);
  }

  private List<WeeklyActivityDtos.SpeakerItem> cleanSpeakers(List<WeeklyActivityDtos.SpeakerItem> raw) {
    if (raw == null || raw.isEmpty()) {
      return List.of();
    }
    List<WeeklyActivityDtos.SpeakerItem> result = new ArrayList<>();
    for (WeeklyActivityDtos.SpeakerItem s : raw) {
      if (s == null) {
        continue;
      }
      String name = Texts.clean(s.name(), 64);
      if (name == null) {
        continue;
      }
      result.add(new WeeklyActivityDtos.SpeakerItem(
          name,
          Texts.clean(s.title(), 100),
          Texts.clean(s.bio(), 300)));
    }
    return result;
  }

  private List<WeeklyActivityDtos.PosterItem> cleanPosters(List<WeeklyActivityDtos.PosterItem> raw) {
    if (raw == null || raw.isEmpty()) {
      return List.of();
    }
    List<WeeklyActivityDtos.PosterItem> result = new ArrayList<>();
    Set<Long> seen = new LinkedHashSet<>();
    for (WeeklyActivityDtos.PosterItem p : raw) {
      if (p == null || p.fileId() <= 0 || !seen.add(p.fileId())) {
        continue;
      }
      if (files.findById(p.fileId()) == null) {
        throw ApiException.badRequest("海报图片（#" + p.fileId() + "）不存在，请重新上传");
      }
      String orientation = p.orientation() == null ? "portrait" : p.orientation().trim().toLowerCase();
      if (!ORIENTATIONS.contains(orientation)) {
        orientation = "portrait";
      }
      result.add(new WeeklyActivityDtos.PosterItem(
          p.fileId(), "/api/v1/weekly/files/" + p.fileId(), orientation, p.allowArticleUse()));
    }
    return result;
  }

  private String toJson(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (JsonProcessingException error) {
      throw new ApiException(500, "JSON 序列化失败");
    }
  }

  private static String stripOuterBookMarks(String raw) {
    if (raw == null) {
      return null;
    }
    String text = raw.trim();
    while (text.startsWith("《") && text.endsWith("》") && text.length() >= 2) {
      text = text.substring(1, text.length() - 1).trim();
    }
    return text;
  }

  private static String joinDistinct(List<String> items, int max) {
    if (items == null || items.isEmpty()) {
      return "";
    }
    Set<String> set = new LinkedHashSet<>();
    for (String item : items) {
      String cleaned = Texts.clean(item, 64);
      if (cleaned != null) {
        set.add(cleaned);
      }
    }
    String joined = String.join(",", set);
    return joined.length() > max ? joined.substring(0, max) : joined;
  }
}
