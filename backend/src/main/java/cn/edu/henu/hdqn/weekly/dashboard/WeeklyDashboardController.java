package cn.edu.henu.hdqn.weekly.dashboard;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditLogView;
import cn.edu.henu.hdqn.system.audit.AuditService;
import cn.edu.henu.hdqn.weekly.activity.WeeklyActivityRepository;
import cn.edu.henu.hdqn.weekly.issue.WeeklyIssueDtos;
import cn.edu.henu.hdqn.weekly.issue.WeeklyIssueRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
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
      long participatingSchoolUnits,
      long participatingCollegeUnits,
      long mySubmittedCount) {
  }

  public record TrendPoint(String label, long schoolCount, long collegeCount) {
  }

  public record NameCount(String name, long count) {
  }

  public record WeeklyDashboardView(
      WeeklyIssueDtos.IssueView activeIssue,
      Totals totals,
      List<NameCount> schoolUnitStats,
      List<NameCount> collegeUnitStats,
      List<TrendPoint> issueTrend,
      List<NameCount> campusDistribution,
      List<AuditLogView> recentLogs) {
  }

  private final WeeklyIssueRepository issues;
  private final WeeklyActivityRepository activities;
  private final AuditService audit;

  public WeeklyDashboardController(
      WeeklyIssueRepository issues,
      WeeklyActivityRepository activities,
      AuditService audit) {
    this.issues = issues;
    this.activities = activities;
    this.audit = audit;
  }

  @GetMapping
  public ApiResponse<WeeklyDashboardView> dashboard(
      @RequestParam(required = false) Long issueId,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {

    WeeklyIssueDtos.IssueView issue = issueId != null ? issues.findById(issueId) : issues.findActive();
    boolean reviewer = user.canReviewWeekly();

    Totals totals;
    List<NameCount> schoolStats = List.of();
    List<NameCount> collegeStats = List.of();
    List<NameCount> campusDist = List.of();

    if (issue == null) {
      totals = new Totals(0, 0, 0, 0, 0, 0, 0, 0, 0);
    } else {
      long myCount = activities.countByIssueAndOwner(issue.id(), user.id());
      if (reviewer) {
        schoolStats = buildActiveUnitStats(issue.id(), "school");
        collegeStats = buildActiveUnitStats(issue.id(), "college");
        totals = new Totals(
            activities.countByIssue(issue.id()),
            activities.countByIssueAndStatus(issue.id(), "approved"),
            activities.countByIssueAndStatus(issue.id(), "pending"),
            activities.countByIssueAndStatus(issue.id(), "rejected"),
            activities.countByIssueAndLevel(issue.id(), "school"),
            activities.countByIssueAndLevel(issue.id(), "college"),
            schoolStats.size(),
            collegeStats.size(),
            myCount);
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
            0, 0, myCount);
      }
    }

    List<WeeklyIssueDtos.IssueView> recent = new ArrayList<>(issues.listRecent(8));
    Collections.reverse(recent);
    List<TrendPoint> trend = reviewer
        ? recent.stream().map(i -> new TrendPoint(i.weekLabel(), i.schoolCount(), i.collegeCount())).toList()
        : List.of();

    List<AuditLogView> logs = reviewer ? audit.recentBySystem(SystemRegistry.WEEKLY, 10) : List.of();

    return ApiResponse.ok(new WeeklyDashboardView(
        issue, totals, schoolStats, collegeStats, trend, campusDist, logs));
  }

  private List<NameCount> buildActiveUnitStats(long issueId, String level) {
    Map<String, Long> byName = new LinkedHashMap<>();
    for (WeeklyActivityRepository.UnitCountRow row : activities.countByUnit(issueId, level)) {
      String name = row.unitName() == null ? "" : row.unitName().trim();
      if (!name.isEmpty() && row.count() > 0) {
        byName.merge(name, row.count(), Long::sum);
      }
    }
    List<NameCount> result = new ArrayList<>(byName.size());
    byName.forEach((name, count) -> result.add(new NameCount(name, count)));
    result.sort(Comparator.comparingLong(NameCount::count).reversed().thenComparing(NameCount::name));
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
