package cn.edu.henu.youth.ledger.meta;

import cn.edu.henu.youth.common.ApiResponse;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.ledger.event.EventRepository;
import cn.edu.henu.youth.ledger.plan.PlanRepository;
import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ledger/meta")
public class MetaController {

  private final JdbcTemplate jdbc;
  private final PlanRepository plans;
  private final EventRepository events;

  public MetaController(JdbcTemplate jdbc, PlanRepository plans, EventRepository events) {
    this.jdbc = jdbc;
    this.plans = plans;
    this.events = events;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> meta() {
    Collator collator = Collator.getInstance(Locale.CHINA);
    TreeSet<String> people = new TreeSet<>(collator);

    for (String column : List.of("publisher", "typesetter", "copywriter", "photographer")) {
      jdbc.queryForList("SELECT DISTINCT " + column + " FROM ledger_articles WHERE " + column
          + " IS NOT NULL AND " + column + " <> ''", String.class)
          .forEach(value -> people.addAll(Texts.splitPeople(value)));
    }
    jdbc.queryForList(
        "SELECT DISTINCT planned_typesetter FROM ledger_plans WHERE planned_typesetter IS NOT NULL AND planned_typesetter <> ''",
        String.class).forEach(value -> people.addAll(Texts.splitPeople(value)));
    people.addAll(events.distinctPeople());

    TreeSet<String> sources = new TreeSet<>(collator);
    jdbc.queryForList("SELECT DISTINCT source FROM ledger_articles WHERE source IS NOT NULL AND source <> ''",
        String.class).forEach(sources::add);

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("people", new ArrayList<>(people));
    body.put("sources", new ArrayList<>(sources));
    body.put("categories", new ArrayList<>(plans.distinctCategories()));
    return ApiResponse.ok(body);
  }
}
