package cn.edu.henu.hdqn.ledger.stats;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.ledger.article.ArticleRepository;
import cn.edu.henu.hdqn.ledger.article.ArticleView;
import cn.edu.henu.hdqn.ledger.plan.PlanService;
import cn.edu.henu.hdqn.ledger.plan.PlanView;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ledger/stats")
@RequireSystem(SystemRegistry.LEDGER)
public class StatsController {

  public record WaitingItem(long id, String title, String typesetter, String publisher, String ownerName,
      LocalDateTime updatedAt) {
  }

  public record RecentArticleItem(long id, String title, String typesetter, String publisher, LocalDate publishDate,
      String url) {
  }

  public record TrendPoint(String month, long count) {
  }

  public record LedgerStatsView(
      String month,
      String today,
      long publishedCount,
      long totalPublished,
      List<WaitingItem> waiting,
      long waitingCount,
      long draftCount,
      long planTotal,
      long planDone,
      long planPending,
      long planOverdue,
      List<ArticleRepository.PersonCount> byPerson,
      List<RecentArticleItem> recent,
      List<PlanView> upcoming,
      List<TrendPoint> trend,
      long minePublished,
      long mineWaiting,
      long minePlanTotal,
      long minePlanDone) {
  }

  private final ArticleRepository articles;
  private final PlanService plans;
  private final ClockService clock;

  public StatsController(ArticleRepository articles, PlanService plans, ClockService clock) {
    this.articles = articles;
    this.plans = plans;
    this.clock = clock;
  }

  @GetMapping
  public ApiResponse<LedgerStatsView> stats(
      @RequestParam(required = false) String month,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    YearMonth target = Texts.parseMonth(month);
    if (target == null) {
      target = YearMonth.from(clock.today());
    }

    List<ArticleView> waiting = articles.waitingList();
    List<PlanView> monthPlans = plans.plansOfMonth(target);
    List<PlanView> upcoming = plans.upcoming(8);
    List<PlanView> myPlans = monthPlans.stream()
        .filter(plan -> plan.ownerId() != null && plan.ownerId().equals(user.id()))
        .toList();

    List<TrendPoint> trend = new ArrayList<>();
    for (int i = 5; i >= 0; i -= 1) {
      YearMonth pointMonth = target.minusMonths(i);
      trend.add(new TrendPoint(pointMonth.toString(), articles.countPublishedInMonth(pointMonth)));
    }

    return ApiResponse.ok(new LedgerStatsView(
        target.toString(),
        clock.todayText(),
        articles.countPublishedInMonth(target),
        articles.countByStatus("published"),
        waiting.stream().map(v -> new WaitingItem(v.id(), v.title(), v.typesetter(), v.publisher(),
            v.ownerName(), v.updatedAt())).toList(),
        waiting.size(),
        articles.countByStatus("draft"),
        monthPlans.size(),
        countState(monthPlans, "done"),
        countState(monthPlans, "pending"),
        countState(monthPlans, "overdue"),
        articles.typesetterWorkload(target, 6),
        articles.recentPublished(8).stream().map(v -> new RecentArticleItem(v.id(), v.title(),
            v.typesetter(), v.publisher(), v.publishDate(), v.url())).toList(),
        upcoming,
        trend,
        articles.countPublishedByOwnerInMonth(user.id(), target),
        articles.countWaitingByOwner(user.id()),
        myPlans.size(),
        countState(myPlans, "done")));
  }

  private long countState(List<PlanView> items, String state) {
    return items.stream().filter(item -> state.equals(item.state())).count();
  }
}
