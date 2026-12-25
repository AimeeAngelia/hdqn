package cn.edu.henu.youth.ledger.stats;

import cn.edu.henu.youth.common.ApiResponse;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.ledger.article.ArticleRepository;
import cn.edu.henu.youth.ledger.article.ArticleView;
import cn.edu.henu.youth.ledger.plan.PlanService;
import cn.edu.henu.youth.ledger.plan.PlanView;
import cn.edu.henu.youth.security.AuthInterceptor;
import cn.edu.henu.youth.security.AuthUser;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ledger/stats")
public class StatsController {

  private final ArticleRepository articles;
  private final PlanService plans;
  private final ClockService clock;

  public StatsController(ArticleRepository articles, PlanService plans, ClockService clock) {
    this.articles = articles;
    this.plans = plans;
    this.clock = clock;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> stats(
      @RequestParam(required = false) String month,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    YearMonth target = Texts.parseMonth(month);
    if (target == null) {
      target = YearMonth.from(clock.today());
    }

    List<ArticleView> waiting = articles.waitingList();
    List<PlanView> monthPlans = plans.plansOfMonth(target);
    List<PlanView> upcoming = plans.upcoming(8);

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("month", target.toString());
    body.put("today", clock.todayText());
    body.put("published_count", articles.countPublishedInMonth(target));
    body.put("total_published", articles.countByStatus("published"));
    body.put("waiting", waiting.stream().map(this::waitingView).toList());
    body.put("waiting_count", waiting.size());
    body.put("draft_count", articles.countByStatus("draft"));
    body.put("plan_total", monthPlans.size());
    body.put("plan_done", countState(monthPlans, "done"));
    body.put("plan_pending", countState(monthPlans, "pending"));
    body.put("plan_overdue", countState(monthPlans, "overdue"));
    body.put("by_person", articles.typesetterWorkload(target, 6));
    body.put("recent", articles.recentPublished(8).stream().map(this::recentView).toList());
    body.put("upcoming", upcoming);

    List<PlanView> myPlans = monthPlans.stream()
        .filter(plan -> plan.ownerId() != null && plan.ownerId().equals(user.id()))
        .toList();
    body.put("mine_published", articles.countPublishedByOwnerInMonth(user.id(), target));
    body.put("mine_waiting", articles.countWaitingByOwner(user.id()));
    body.put("mine_plan_total", myPlans.size());
    body.put("mine_plan_done", countState(myPlans, "done"));

    List<Map<String, Object>> trend = new ArrayList<>();
    for (int i = 5; i >= 0; i -= 1) {
      YearMonth pointMonth = target.minusMonths(i);
      Map<String, Object> point = new LinkedHashMap<>();
      point.put("month", pointMonth.toString());
      point.put("count", articles.countPublishedInMonth(pointMonth));
      trend.add(point);
    }
    body.put("trend", trend);
    return ApiResponse.ok(body);
  }

  private long countState(List<PlanView> items, String state) {
    return items.stream().filter(item -> state.equals(item.state())).count();
  }

  private Map<String, Object> waitingView(ArticleView view) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("id", view.id());
    map.put("title", view.title());
    map.put("typesetter", view.typesetter());
    map.put("publisher", view.publisher());
    map.put("owner_name", view.ownerName());
    map.put("updated_at", view.updatedAt());
    return map;
  }

  private Map<String, Object> recentView(ArticleView view) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("id", view.id());
    map.put("title", view.title());
    map.put("typesetter", view.typesetter());
    map.put("publisher", view.publisher());
    map.put("publish_date", view.publishDate());
    map.put("url", view.url());
    return map;
  }
}
