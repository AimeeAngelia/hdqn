package cn.edu.henu.hdqn.weekly.dashboard;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditLogView;
import cn.edu.henu.hdqn.system.audit.AuditService;
import cn.edu.henu.hdqn.system.dict.DictRepository;
import cn.edu.henu.hdqn.weekly.activity.WeeklyActivityRepository;
import cn.edu.henu.hdqn.weekly.issue.WeeklyIssueDtos;
import cn.edu.henu.hdqn.weekly.issue.WeeklyIssueRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/weekly/dashboard")
@RequireSystem(SystemRegistry.WEEKLY)
public class WeeklyDashboardController {

  public record Totals(
      long totalActivities,
      long approvedCount,
      long pendingCount,
      long rejectedCount,
      long schoolCount,
      long collegeCount,
      long mySubmittedCount) {
  }

  public record UnitCoverageItem(long unitId, String unitName, long count, boolean submitted) {
  }

  public record TrendPoint(String label, long schoolCount, long collegeCount) {
  }

  public record NameCount(String name, long count) {
  }

  public record WeeklyDashboardView(
      WeeklyIssueDtos.IssueView activeIssue,
      Totals totals,
      List<UnitCoverageItem> schoolUnitCoverage,
      List<UnitCoverageItem> collegeUnitCoverage,
      List<TrendPoint> issueTrend,
      List<NameCount> campusDistribution,
      List<AuditLogView> recentLogs) {
  }

  private final WeeklyIssueRepository issues;
  private final WeeklyActivityRepository activities;
  private final DictRepository dicts;
  private final AuditService audit;

  public WeeklyDashboardController(
      WeeklyIssueRepository issues,
      WeeklyActivityRepository activities,
      DictRepository dicts,
      AuditService audit) {
    this.issues = issues;
    this.activities = activities;
    this.dicts = dicts;
    this.audit = audit;
  }

  @GetMapping
  public ApiResponse<WeeklyDashboardView> dashboard(
      @RequestParam(required = false) Long issueId,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {

    WeeklyIssueDtos.IssueView issue = issueId != null ? issues.findById(issueId) : issues.findActive();
    boolean reviewer = user.canReviewWeekly();

    Totals totals;
    List<UnitCoverageItem> schoolCoverage = List.of();
    List<UnitCoverageItem> collegeCoverage = List.of();
    List<NameCount> campusDist = List.of();

    if (issue == null) {
      totals = new Totals(0, 0, 0, 0, 0, 0, 0);
    } else {
      long myCount = activities.countByIssueAndOwner(issue.id(), user.id());
      if (reviewer) {
        totals = new Totals(
            activities.countByIssue(issue.id()),
            activities.countByIssueAndStatus(issue.id(), "approved"),
            activities.countByIssueAndStatus(issue.id(), "pending"),
            activities.countByIssueAndStatus(issue.id(), "rejected"),
            activities.countByIssueAndLevel(issue.id(), "school"),
            activities.countByIssueAndLevel(issue.id(), "college"),
            myCount);
        schoolCoverage = buildCoverage(issue.id(), "school", "committeeunits");
        collegeCoverage = buildCoverage(issue.id(), "college", "colleges");
        campusDist = buildCampusDistribution(issue.id());
      } else {
        long mineApproved = activities.count(new WeeklyActivityRepository.QueryFilter(
            issue.id(), null, null, "approved", null, null, user.id(), 1, 1));
        long minePending = activities.count(new WeeklyActivityRepository.QueryFilter(
            issue.id(), null, null, "pending", null, null, user.id(), 1, 1));
        long mineRejected = activities.count(new WeeklyActivityRepository.QueryFilter(
            issue.id(), null, null, "rejected", null, null, user.id(), 1, 1));
        totals = new Totals(myCount, mineApproved, minePending, mineRejected,
            user.isWeeklyDeptReporter() ? myCount : 0,
            user.isWeeklyCollegeReporter() ? myCount : 0,
            myCount);
      }
    }

    List<WeeklyIssueDtos.IssueView> recent = new ArrayList<>(issues.listRecent(8));
    Collections.reverse(recent);
    List<TrendPoint> trend = reviewer
        ? recent.stream().map(i -> new TrendPoint(i.weekLabel(), i.schoolCount(), i.collegeCount())).toList()
        : List.of();

    List<AuditLogView> logs = reviewer ? audit.recentBySystem(SystemRegistry.WEEKLY, 10) : List.of();

    return ApiResponse.ok(new WeeklyDashboardView(
        issue, totals, schoolCoverage, collegeCoverage, trend, campusDist, logs));
  }

  private List<UnitCoverageItem> buildCoverage(long issueId, String level, String dictType) {
    List<DictRepository.DictItem> units = dicts.list(dictType);
    List<WeeklyActivityRepository.UnitCountRow> counts = activities.countByUnit(issueId, level);
    Map<Long, Long> byId = new LinkedHashMap<>();
    Map<String, Long> byName = new LinkedHashMap<>();
    for (WeeklyActivityRepository.UnitCountRow row : counts) {
      if (row.unitId() != null) {
        byId.merge(row.unitId(), row.count(), Long::sum);
      }
      if (row.unitName() != null) {
        byName.merge(row.unitName().trim(), row.count(), Long::sum);
      }
    }
    List<UnitCoverageItem> result = new ArrayList<>(units.size());
    for (DictRepository.DictItem u : units) {
      long cnt = byId.getOrDefault(u.id(), byName.getOrDefault(u.name().trim(), 0L));
      result.add(new UnitCoverageItem(u.id(), u.name(), cnt, cnt > 0));
    }
    return result;
  }

  private List<NameCount> buildCampusDistribution(long issueId) {
    Map<String, Long> counter = new LinkedHashMap<>();
    for (String csv : activities.listCampusesByIssue(issueId)) {
      if (csv == null || csv.isBlank()) {
        continue;
      }
      for (String part : csv.split(",")) {
        String campus = part.trim();
        if (!campus.isEmpty()) {
          counter.merge(campus, 1L, Long::sum);
        }
      }
    }
    return counter.entrySet().stream()
        .map(e -> new NameCount(e.getKey(), e.getValue()))
        .toList();
  }
}
