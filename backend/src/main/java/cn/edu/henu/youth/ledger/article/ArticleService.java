package cn.edu.henu.youth.ledger.article;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.ledger.plan.PlanService;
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
public class ArticleService {

  public record ArticleInput(String title, String status, String url, String publisher, String typesetter,
      String copywriter, String photographer, String source, String publishDate, String remark, Long planId,
      Boolean force) {
  }

  public record ImportRow(Integer rowNumber, String title, String status, String url, String publisher,
      String typesetter, String copywriter, String photographer, String source, String publishDate, String remark) {
  }

  private record ParsedInput(String title, String status, String url, String publisher, String typesetter,
      String copywriter, String photographer, String source, LocalDate publishDate, String remark) {
  }

  private static final Set<String> STATUSES = Set.of("draft", "laid_out", "published");

  private final ArticleRepository articles;
  private final PlanService plans;
  private final AuditService audit;
  private final ClockService clock;

  public ArticleService(ArticleRepository articles, PlanService plans, AuditService audit, ClockService clock) {
    this.articles = articles;
    this.plans = plans;
    this.audit = audit;
    this.clock = clock;
  }

  public Map<String, Object> list(String status, String monthText, String keyword, String person, boolean mine,
      AuthUser user) {
    YearMonth month = Texts.parseMonth(monthText);
    List<ArticleView> items = articles.list(status, month, keyword, person, mine ? user.id() : null);
    YearMonth summaryMonth = month == null ? YearMonth.from(clock.today()) : month;

    Map<String, Object> summary = new LinkedHashMap<>();
    summary.put("published", articles.countPublishedInMonth(summaryMonth));
    summary.put("laid_out", articles.countByStatus("laid_out"));
    summary.put("draft", articles.countByStatus("draft"));

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("items", items);
    body.put("summary", summary);
    return body;
  }

  public ArticleView view(long id) {
    ArticleView row = articles.findById(id);
    if (row == null) {
      throw ApiException.notFound("推文记录不存在");
    }
    return row;
  }

  private ParsedInput parse(ArticleInput input) {
    String title = Texts.clean(input.title(), 200);
    if (title == null) {
      throw ApiException.badRequest("请填写文章标题");
    }
    String status = Texts.normalizeArticleStatus(input.status());
    if (status == null || !STATUSES.contains(status)) {
      throw ApiException.badRequest("状态不合法");
    }

    LocalDate publishDate = null;
    if ("published".equals(status)) {
      publishDate = Texts.parseDate(input.publishDate());
      if (publishDate == null) {
        publishDate = clock.today();
      }
    }

    String url = Texts.clean(input.url(), 500);
    if ("published".equals(status) && url == null) {
      throw ApiException.badRequest("已发表的文章请填写文章链接");
    }
    if (url != null && !Texts.isHttpUrl(url)) {
      throw ApiException.badRequest("文章链接需以 http:// 或 https:// 开头");
    }

    return new ParsedInput(title, status, url,
        Texts.cleanPeople(input.publisher(), 200),
        Texts.cleanPeople(input.typesetter(), 200),
        Texts.cleanPeople(input.copywriter(), 200),
        Texts.cleanPeople(input.photographer(), 200),
        Texts.clean(input.source(), 100),
        publishDate, Texts.clean(input.remark(), 1000));
  }

  @Transactional
  public Map<String, Object> create(ArticleInput input, AuthUser user, String ip) {
    ParsedInput data = parse(input);
    if (!Boolean.TRUE.equals(input.force())) {
      ensureUniqueTitle(data.title(), null);
    }
    long id = articles.insert(data.title(), data.status(), data.url(), data.publisher(), data.typesetter(),
        data.copywriter(), data.photographer(), data.source(), data.publishDate(), data.remark(),
        user.id(), clock.now());

    PlanService.LinkedPlan linked = null;
    if (input.planId() != null) {
      linked = plans.linkForArticle(id, input.planId(), user, ip);
    } else if ("published".equals(data.status())) {
      linked = plans.autoLinkPublished(id, data.title(), data.publishDate());
    }

    ArticleView created = view(id);
    audit.log("ledger", user, "article.create", "article", id,
        "新增推文「" + data.title() + "」（" + AuditService.articleStatusLabel(data.status()) + "）",
        Map.of("record", snapshot(created)), ip);

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("item", created);
    body.put("linked_plan", linked);
    return body;
  }

  @Transactional
  public Map<String, Object> update(long id, ArticleInput input, AuthUser user, String ip) {
    ArticleView existing = articles.findById(id);
    if (existing == null) {
      throw ApiException.notFound("推文记录不存在");
    }
    requireOwner(existing.ownerId(), user, "只能修改自己录入的推文");

    ParsedInput data = parse(input);
    if (!Boolean.TRUE.equals(input.force())) {
      ensureUniqueTitle(data.title(), id);
    }
    articles.update(id, data.title(), data.status(), data.url(), data.publisher(), data.typesetter(),
        data.copywriter(), data.photographer(), data.source(), data.publishDate(), data.remark(), clock.now());

    PlanService.LinkedPlan linked = null;
    if (input.planId() != null) {
      linked = plans.linkForArticle(id, input.planId(), user, ip);
    } else if (existing.planId() != null) {
      plans.unlinkByArticle(id);
    }

    ArticleView updated = view(id);
    List<String> changes = new ArrayList<>();
    AuditService.addChange(changes, "状态", AuditService.articleStatusLabel(existing.status()),
        AuditService.articleStatusLabel(data.status()));
    AuditService.addChange(changes, "标题", existing.title(), data.title());
    AuditService.addChange(changes, "排版人", existing.typesetter(), data.typesetter());
    AuditService.addChange(changes, "发表人", existing.publisher(), data.publisher());
    AuditService.addChange(changes, "文案", existing.copywriter(), data.copywriter());
    AuditService.addChange(changes, "图片", existing.photographer(), data.photographer());
    AuditService.addChange(changes, "来源", existing.source(), data.source());
    AuditService.addChange(changes, "发表日期", existing.publishDate(), data.publishDate());
    AuditService.addChange(changes, "文章链接", existing.url(), data.url());
    AuditService.addChange(changes, "备注", existing.remark(), data.remark());

    audit.log("ledger", user, "article.update", "article", id,
        "修改推文「" + data.title() + "」" + (changes.isEmpty() ? "" : "：" + AuditService.join(changes)),
        Map.of("before", snapshot(existing), "after", snapshot(updated)), ip);

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("item", updated);
    body.put("linked_plan", linked);
    return body;
  }

  @Transactional
  public void delete(long id, AuthUser user, String ip) {
    ArticleView existing = articles.findById(id);
    if (existing == null) {
      throw ApiException.notFound("推文记录不存在");
    }
    requireOwner(existing.ownerId(), user, "只能删除自己录入的推文");

    plans.unlinkByArticle(id);
    articles.delete(id);

    audit.log("ledger", user, "article.delete", "article", id, "删除推文「" + existing.title() + "」",
        Map.of("record", snapshot(existing)), ip);
  }

  @Transactional
  public int bulkDelete(List<Long> ids, AuthUser user, String ip) {
    if (ids == null || ids.isEmpty()) {
      throw ApiException.badRequest("请选择要删除的推文");
    }
    List<ArticleView> removed = new ArrayList<>();
    for (Long id : ids) {
      if (id == null) {
        continue;
      }
      ArticleView existing = articles.findById(id);
      if (existing == null) {
        continue;
      }
      requireOwner(existing.ownerId(), user, "选中项里包含非本人录入的推文，无法批量删除");
      plans.unlinkByArticle(id);
      articles.delete(id);
      removed.add(existing);
    }

    audit.log("ledger", user, "article.bulk_delete", "article", null, "批量删除 " + removed.size() + " 条推文",
        Map.of("removed", removed.stream().map(row -> row.id() + " " + row.title()).toList()), ip);
    return removed.size();
  }

  @Transactional
  public Map<String, Object> importRows(List<ImportRow> rows, AuthUser user, String ip) {
    if (rows == null || rows.isEmpty()) {
      throw ApiException.badRequest("没有可导入的数据");
    }
    Set<String> seen = new HashSet<>();
    for (ArticleRepository.TitleRow row : articles.titleIndex()) {
      seen.add(Texts.normTitle(row.title()));
    }
    int inserted = 0;
    int skipped = 0;
    int linked = 0;
    List<String> errors = new ArrayList<>();

    for (int index = 0; index < rows.size(); index += 1) {
      ImportRow row = rows.get(index);
      int rowNumber = row.rowNumber() == null ? index + 1 : row.rowNumber();
      String label = "第 " + rowNumber + " 行";

      String title = Texts.clean(row.title(), 200);
      if (title == null) {
        errors.add(label + "：标题为空");
        continue;
      }
      String status = Texts.normalizeArticleStatus(row.status());
      if (status == null) {
        errors.add(label + "：状态无法识别（应为 未排版 / 已排版未发表 / 已发表）");
        continue;
      }

      LocalDate publishDate = Texts.parseDate(row.publishDate());
      String url = Texts.clean(row.url(), 500);

      if ("published".equals(status)) {
        if (publishDate == null) {
          errors.add(label + "：已发表但缺少有效发表日期");
          continue;
        }
        if (url == null) {
          errors.add(label + "：已发表但缺少文章链接");
          continue;
        }
      } else {
        publishDate = null;
      }
      if (url != null && !Texts.isHttpUrl(url)) {
        errors.add(label + "：文章链接格式不正确");
        continue;
      }

      String key = Texts.normTitle(title);
      if (!seen.add(key)) {
        skipped += 1;
        continue;
      }

      long id = articles.insert(title, status, url,
          Texts.cleanPeople(row.publisher(), 200),
          Texts.cleanPeople(row.typesetter(), 200),
          Texts.cleanPeople(row.copywriter(), 200),
          Texts.cleanPeople(row.photographer(), 200),
          Texts.clean(row.source(), 100),
          publishDate, Texts.clean(row.remark(), 1000), user.id(), clock.now());
      inserted += 1;

      if ("published".equals(status) && plans.autoLinkPublished(id, title, publishDate) != null) {
        linked += 1;
      }
    }

    audit.log("ledger", user, "article.import", "article", null,
        "导入推文台账：新增 " + inserted + " 条，跳过重复 " + skipped + " 条"
            + (errors.isEmpty() ? "" : "，" + errors.size() + " 行有误"),
        Map.of("inserted", inserted, "skipped", skipped, "errors", errors), ip);

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("inserted", inserted);
    result.put("skipped", skipped);
    result.put("errors", errors);
    result.put("linked", linked);
    return result;
  }

  private void ensureUniqueTitle(String title, Long excludeId) {
    String key = Texts.normTitle(title);
    if (key.isEmpty()) {
      return;
    }
    for (ArticleRepository.TitleRow row : articles.titleIndex()) {
      if (excludeId != null && row.id() == excludeId) {
        continue;
      }
      if (!key.equals(Texts.normTitle(row.title()))) {
        continue;
      }
      String state = Texts.ARTICLE_STATUS_LABEL.getOrDefault(row.status(), row.status());
      String date = row.publishDate() == null ? "" : " · " + Texts.formatDate(row.publishDate());
      throw ApiException.conflict("已存在同名推文「" + row.title() + "」（" + state + date + "，记录 #" + row.id()
          + "）。如果是不同稿件，请在标题里加区分，例如期数或栏目名。");
    }
  }

  private void requireOwner(Long ownerId, AuthUser user, String message) {
    if (user.isAdmin()) {
      return;
    }
    if (ownerId == null || !ownerId.equals(user.id())) {
      throw ApiException.forbidden(message);
    }
  }

  private Map<String, Object> snapshot(ArticleView view) {
    return AuditService.snapshot(
        "id", view.id(),
        "title", view.title(),
        "status", view.status(),
        "url", view.url(),
        "publisher", view.publisher(),
        "typesetter", view.typesetter(),
        "copywriter", view.copywriter(),
        "photographer", view.photographer(),
        "source", view.source(),
        "publish_date", view.publishDate(),
        "plan_id", view.planId(),
        "remark", view.remark(),
        "owner_id", view.ownerId());
  }
}
