package cn.edu.henu.youth.ledger.plan;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.ledger.article.ArticleRepository;
import cn.edu.henu.youth.ledger.article.ArticleView;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.system.audit.AuditService;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlanService {

  public record PlanInput(String plannedDate, String title, String plannedTypesetter, String category, String remark) {
  }

  public record ImportRow(Integer rowNumber, String plannedDate, String title, String plannedTypesetter,
      String category, String remark) {
  }

  public record LinkedPlan(long id, String title, LocalDate plannedDate) {
  }

  private final PlanRepository plans;
  private final ArticleRepository articles;
  private final AuditService audit;
  private final ClockService clock;

  public PlanService(PlanRepository plans, ArticleRepository articles, AuditService audit, ClockService clock) {
    this.plans = plans;
    this.articles = articles;
    this.audit = audit;
    this.clock = clock;
  }

  public Map<String, Object> list(String monthText, String state, String keyword, boolean mine, AuthUser user) {
    YearMonth month = Texts.parseMonth(monthText);
    Long ownerId = mine ? user.id() : null;
    List<PlanView> all = plans.list(month, keyword, ownerId).stream().map(this::toView).toList();

    Map<String, Object> summary = new LinkedHashMap<>();
    summary.put("total", all.size());
    summary.put("done", all.stream().filter(item -> "done".equals(item.state())).count());
    summary.put("pending", all.stream().filter(item -> "pending".equals(item.state())).count());
    summary.put("overdue", all.stream().filter(item -> "overdue".equals(item.state())).count());

    List<PlanView> items = state == null || state.isBlank() || "all".equals(state)
        ? all
        : all.stream().filter(item -> state.equals(item.state())).toList();

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("items", items);
    body.put("summary", summary);
    body.put("month", month == null ? null : month.toString());
    return body;
  }

  public PlanView view(long id) {
    PlanRepository.PlanQueryRow row = plans.findView(id);
    if (row == null) {
      throw ApiException.notFound("计划不存在");
    }
    return toView(row);
  }

  public List<PlanView> plansOfMonth(YearMonth month) {
    return plans.listByMonth(month).stream().map(this::toView).toList();
  }

  public List<PlanView> upcoming(int limit) {
    return plans.upcoming(clock.today(), limit).stream().map(this::toView).toList();
  }

  private PlanView toView(PlanRepository.PlanQueryRow row) {
    PlanRepository.PlanRow plan = row.plan();
    String state = planState(plan.plannedDate(), row.articleStatus());
    return new PlanView(plan.id(), plan.plannedDate(), plan.title(), plan.plannedTypesetter(), plan.category(),
        plan.remark(), plan.articleId(), plan.source(), plan.ownerId(), row.ownerName(), row.ownerUsername(),
        row.articleStatus(), row.articleUrl(), row.articlePublisher(), row.articleTypesetter(),
        row.articlePublishDate(), plan.createdAt(), plan.updatedAt(), state);
  }

  /** 计划状态不落库，按计划日期、关联推文状态与业务时区当天实时计算。 */
  public String planState(LocalDate plannedDate, String articleStatus) {
    if ("published".equals(articleStatus)) {
      return "done";
    }
    if (plannedDate != null && plannedDate.isBefore(clock.today())) {
      return "overdue";
    }
    return "pending";
  }

  @Transactional
  public PlanView create(PlanInput input, AuthUser user, String ip) {
    LocalDate plannedDate = Texts.parseDate(input.plannedDate());
    if (plannedDate == null) {
      throw ApiException.badRequest("请选择计划发布日期");
    }
    String title = Texts.clean(input.title(), 200);
    if (title == null) {
      throw ApiException.badRequest("请填写计划发布的文章标题");
    }

    long id = plans.insert(plannedDate, title, Texts.clean(input.plannedTypesetter(), 50),
        Texts.clean(input.category(), 50), Texts.clean(input.remark(), 1000), "manual", user.id(), clock.now());

    PlanView created = view(id);
    audit.log("ledger", user, "plan.create", "plan", id,
        "新增计划「" + title + "」（" + plannedDate + "）", Map.of("record", snapshot(created)), ip);
    return created;
  }

  @Transactional
  public PlanView update(long id, PlanInput input, AuthUser user, String ip) {
    PlanRepository.PlanRow existing = plans.findRow(id);
    if (existing == null) {
      throw ApiException.notFound("计划不存在");
    }
    requireOwner(existing.ownerId(), user, "只能修改自己录入的计划");

    LocalDate plannedDate = Texts.parseDate(input.plannedDate());
    if (plannedDate == null) {
      throw ApiException.badRequest("请选择计划发布日期");
    }
    String title = Texts.clean(input.title(), 200);
    if (title == null) {
      throw ApiException.badRequest("请填写计划发布的文章标题");
    }
    String typesetter = Texts.clean(input.plannedTypesetter(), 50);
    String category = Texts.clean(input.category(), 50);
    String remark = Texts.clean(input.remark(), 1000);

    plans.update(id, plannedDate, title, typesetter, category, remark, clock.now());

    List<String> changes = new ArrayList<>();
    AuditService.addChange(changes, "计划日期", existing.plannedDate(), plannedDate);
    AuditService.addChange(changes, "标题", existing.title(), title);
    AuditService.addChange(changes, "计划排版人", existing.plannedTypesetter(), typesetter);
    AuditService.addChange(changes, "栏目", existing.category(), category);
    AuditService.addChange(changes, "备注", existing.remark(), remark);

    PlanView updated = view(id);
    audit.log("ledger", user, "plan.update", "plan", id,
        "修改计划「" + title + "」" + (changes.isEmpty() ? "" : "：" + AuditService.join(changes)),
        Map.of("before", snapshot(existing), "after", snapshot(updated)), ip);
    return updated;
  }

  @Transactional
  public void delete(long id, AuthUser user, String ip) {
    PlanRepository.PlanRow existing = plans.findRow(id);
    if (existing == null) {
      throw ApiException.notFound("计划不存在");
    }
    requireOwner(existing.ownerId(), user, "只能删除自己录入的计划");

    if (existing.articleId() != null) {
      articles.updatePlanId(existing.articleId(), null);
    }
    plans.delete(id);

    audit.log("ledger", user, "plan.delete", "plan", id,
        "删除计划「" + existing.title() + "」（" + existing.plannedDate() + "）",
        Map.of("record", snapshot(existing)), ip);
  }

  @Transactional
  public int bulkDelete(List<Long> ids, AuthUser user, String ip) {
    if (ids == null || ids.isEmpty()) {
      throw ApiException.badRequest("请选择要删除的计划");
    }
    List<PlanRepository.PlanRow> removed = new ArrayList<>();
    for (Long id : ids) {
      if (id == null) {
        continue;
      }
      PlanRepository.PlanRow row = plans.findRow(id);
      if (row == null) {
        continue;
      }
      requireOwner(row.ownerId(), user, "选中项里包含非本人录入的计划，无法批量删除");
      if (row.articleId() != null) {
        articles.updatePlanId(row.articleId(), null);
      }
      plans.delete(id);
      removed.add(row);
    }
    audit.log("ledger", user, "plan.bulk_delete", "plan", null, "批量删除 " + removed.size() + " 条计划",
        Map.of("removed", removed.stream().map(row -> row.plannedDate() + " " + row.title()).toList()), ip);
    return removed.size();
  }

  @Transactional
  public PlanView link(long planId, long articleId, AuthUser user, String ip) {
    PlanRepository.PlanRow plan = plans.findRow(planId);
    if (plan == null) {
      throw ApiException.notFound("计划不存在");
    }
    ArticleView article = articles.findById(articleId);
    if (article == null) {
      throw ApiException.notFound("推文记录不存在");
    }
    requireOwner(plan.ownerId(), user, "只能操作自己录入的计划");
    requireOwner(article.ownerId(), user, "只能关联自己录入的推文");

    if (plan.articleId() != null && plan.articleId() != articleId) {
      articles.updatePlanId(plan.articleId(), null);
    }
    plans.clearByArticleId(articleId, clock.now());
    plans.setArticle(planId, articleId, clock.now());
    articles.updatePlanId(articleId, planId);

    PlanView updated = view(planId);
    audit.log("ledger", user, "plan.link", "plan", planId,
        "将推文「" + article.title() + "」关联到计划「" + plan.title() + "」（" + plan.plannedDate() + "）", null, ip);
    return updated;
  }

  @Transactional
  public void unlink(long planId, AuthUser user, String ip) {
    PlanRepository.PlanRow plan = plans.findRow(planId);
    if (plan == null) {
      throw ApiException.notFound("计划不存在");
    }
    requireOwner(plan.ownerId(), user, "只能操作自己录入的计划");

    if (plan.articleId() != null) {
      articles.updatePlanId(plan.articleId(), null);
    }
    plans.setArticle(planId, null, clock.now());

    audit.log("ledger", user, "plan.unlink", "plan", planId, "解除计划「" + plan.title() + "」的推文关联", null, ip);
  }

  /** 台账侧发起的关联：允许把尚未被占用的他人计划挂到自己录入的推文下。 */
  @Transactional
  public LinkedPlan linkForArticle(long articleId, long planId, AuthUser user, String ip) {
    PlanRepository.PlanRow plan = plans.findRow(planId);
    if (plan == null) {
      throw ApiException.notFound("所选工作计划不存在");
    }
    ArticleView article = articles.findById(articleId);
    if (article == null) {
      throw ApiException.notFound("推文记录不存在");
    }
    requireOwner(article.ownerId(), user, "只能关联自己录入的推文");

    if (plan.articleId() != null && plan.articleId() != articleId) {
      if (!user.isAdmin()) {
        throw ApiException.conflict("该计划已被其他推文占用，请联系管理员解除关联");
      }
      articles.updatePlanId(plan.articleId(), null);
    }

    plans.clearByArticleId(articleId, clock.now());
    plans.setArticle(planId, articleId, clock.now());
    articles.updatePlanId(articleId, planId);

    audit.log("ledger", user, "plan.link", "plan", planId,
        "将推文「" + article.title() + "」关联到计划「" + plan.title() + "」（" + plan.plannedDate() + "）", null, ip);
    return new LinkedPlan(plan.id(), plan.title(), plan.plannedDate());
  }

  /** 已发表推文按归一化标题 + 最接近日期自动关联未占用计划。 */
  @Transactional
  public LinkedPlan autoLinkPublished(long articleId, String title, LocalDate publishDate) {
    String target = Texts.normTitle(title);
    if (target.isEmpty()) {
      return null;
    }
    List<PlanRepository.PlanRow> candidates = plans.unlinked().stream()
        .filter(plan -> Texts.normTitle(plan.title()).equals(target))
        .sorted((a, b) -> Long.compare(
            Math.abs(clock.diffDays(a.plannedDate(), publishDate)),
            Math.abs(clock.diffDays(b.plannedDate(), publishDate))))
        .toList();
    if (candidates.isEmpty()) {
      return null;
    }
    PlanRepository.PlanRow hit = candidates.get(0);
    plans.setArticle(hit.id(), articleId, clock.now());
    articles.updatePlanId(articleId, hit.id());
    return new LinkedPlan(hit.id(), hit.title(), hit.plannedDate());
  }

  @Transactional
  public void unlinkByArticle(long articleId) {
    plans.clearByArticleId(articleId, clock.now());
    articles.updatePlanId(articleId, null);
  }

  @Transactional
  public Map<String, Object> importRows(List<ImportRow> rows, AuthUser user, String ip) {
    if (rows == null || rows.isEmpty()) {
      throw ApiException.badRequest("没有可导入的数据");
    }
    Set<String> seen = new HashSet<>();
    for (PlanRepository.PlanQueryRow row : plans.list(null, null, null)) {
      seen.add(row.plan().plannedDate() + "|" + Texts.normTitle(row.plan().title()));
    }

    int inserted = 0;
    int skipped = 0;
    List<String> errors = new ArrayList<>();

    for (int index = 0; index < rows.size(); index += 1) {
      ImportRow row = rows.get(index);
      int rowNumber = row.rowNumber() == null ? index + 1 : row.rowNumber();
      String label = "第 " + rowNumber + " 行";
      LocalDate plannedDate = Texts.parseDate(row.plannedDate());
      String title = Texts.clean(row.title(), 200);
      if (plannedDate == null) {
        errors.add(label + "：日期无效");
        continue;
      }
      if (title == null) {
        errors.add(label + "：标题为空");
        continue;
      }
      String key = plannedDate + "|" + Texts.normTitle(title);
      if (!seen.add(key)) {
        skipped += 1;
        continue;
      }
      plans.insert(plannedDate, title, Texts.clean(row.plannedTypesetter(), 50), Texts.clean(row.category(), 50),
          Texts.clean(row.remark(), 1000), "import", user.id(), clock.now());
      inserted += 1;
    }

    audit.log("ledger", user, "plan.import", "plan", null,
        "导入发布计划：新增 " + inserted + " 条，跳过重复 " + skipped + " 条"
            + (errors.isEmpty() ? "" : "，" + errors.size() + " 行有误"),
        Map.of("inserted", inserted, "skipped", skipped, "errors", errors), ip);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("inserted", inserted);
    result.put("skipped", skipped);
    result.put("errors", errors);
    return result;
  }

  private void requireOwner(Long ownerId, AuthUser user, String message) {
    if (user.isAdmin()) {
      return;
    }
    if (ownerId == null || !ownerId.equals(user.id())) {
      throw ApiException.forbidden(message);
    }
  }

  private Map<String, Object> snapshot(PlanView view) {
    return AuditService.snapshot(
        "id", view.id(),
        "planned_date", view.plannedDate(),
        "title", view.title(),
        "planned_typesetter", view.plannedTypesetter(),
        "category", view.category(),
        "remark", view.remark(),
        "article_id", view.articleId());
  }

  private Map<String, Object> snapshot(PlanRepository.PlanRow row) {
    return AuditService.snapshot(
        "id", row.id(),
        "planned_date", row.plannedDate(),
        "title", row.title(),
        "planned_typesetter", row.plannedTypesetter(),
        "category", row.category(),
        "remark", row.remark(),
        "article_id", row.articleId());
  }
}
