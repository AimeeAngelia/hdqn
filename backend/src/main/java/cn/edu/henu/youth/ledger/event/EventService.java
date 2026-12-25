package cn.edu.henu.youth.ledger.event;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.system.audit.AuditService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventService {

  public record ImportRow(Integer rowNumber, String eventDate, String name, String location, String chief,
      String hostCamera, String sideCamera, String copywriter, String typesetter, String editor, String duty,
      String remark) {
  }

  private final EventRepository events;
  private final AuditService audit;
  private final ClockService clock;

  public EventService(EventRepository events, AuditService audit, ClockService clock) {
    this.events = events;
    this.audit = audit;
    this.clock = clock;
  }

  public Map<String, Object> list(String keyword, boolean mine, AuthUser user) {
    return Map.of("items", events.list(keyword, mine ? user.id() : null));
  }

  public EventView view(long id) {
    EventView row = events.findById(id);
    if (row == null) {
      throw ApiException.notFound("活动不存在");
    }
    return row;
  }

  private EventInput parse(EventInput input) {
    LocalDate date = input.eventDate();
    if (date == null) {
      throw ApiException.badRequest("请选择活动时间");
    }
    String name = Texts.clean(input.name(), 100);
    if (name == null) {
      throw ApiException.badRequest("请填写活动名称");
    }
    return new EventInput(name, date, Texts.clean(input.location(), 200), Texts.clean(input.chief(), 50),
        Texts.clean(input.hostCamera(), 50), Texts.clean(input.sideCamera(), 50),
        Texts.clean(input.copywriter(), 50), Texts.clean(input.typesetter(), 50),
        Texts.clean(input.editor(), 50), Texts.clean(input.duty(), 50), Texts.clean(input.remark(), 1000));
  }

  @Transactional
  public EventView create(EventInput input, AuthUser user, String ip) {
    EventInput data = parse(input);
    long id = events.insert(data, "manual", user.id(), clock.now());
    EventView created = view(id);
    audit.log("ledger", user, "event.create", "event", id,
        "新增大型活动「" + data.name() + "」（" + data.eventDate() + "）",
        Map.of("record", snapshot(created)), ip);
    return created;
  }

  @Transactional
  public EventView update(long id, EventInput input, AuthUser user, String ip) {
    EventView existing = events.findById(id);
    if (existing == null) {
      throw ApiException.notFound("活动不存在");
    }
    requireOwner(existing.ownerId(), user, "只能修改自己录入的活动");

    EventInput data = parse(input);
    events.update(id, data, clock.now());

    EventView updated = view(id);
    List<String> changes = new ArrayList<>();
    AuditService.addChange(changes, "活动名称", existing.name(), data.name());
    AuditService.addChange(changes, "活动时间", existing.eventDate(), data.eventDate());
    AuditService.addChange(changes, "活动地点", existing.location(), data.location());
    AuditService.addChange(changes, "总负责人", existing.chief(), data.chief());
    AuditService.addChange(changes, "主机位", existing.hostCamera(), data.hostCamera());
    AuditService.addChange(changes, "侧机位", existing.sideCamera(), data.sideCamera());
    AuditService.addChange(changes, "推文内容人员", existing.copywriter(), data.copywriter());
    AuditService.addChange(changes, "推文排版人员", existing.typesetter(), data.typesetter());
    AuditService.addChange(changes, "剪辑人员", existing.editor(), data.editor());
    AuditService.addChange(changes, "值班信息", existing.duty(), data.duty());
    AuditService.addChange(changes, "备注", existing.remark(), data.remark());

    audit.log("ledger", user, "event.update", "event", id,
        "修改大型活动「" + data.name() + "」" + (changes.isEmpty() ? "" : "：" + AuditService.join(changes)),
        Map.of("before", snapshot(existing), "after", snapshot(updated)), ip);
    return updated;
  }

  @Transactional
  public void delete(long id, AuthUser user, String ip) {
    EventView existing = events.findById(id);
    if (existing == null) {
      throw ApiException.notFound("活动不存在");
    }
    requireOwner(existing.ownerId(), user, "只能删除自己录入的活动");

    events.delete(id);
    audit.log("ledger", user, "event.delete", "event", id,
        "删除大型活动「" + existing.name() + "」（" + existing.eventDate() + "）",
        Map.of("record", snapshot(existing)), ip);
  }

  @Transactional
  public Map<String, Object> importRows(List<ImportRow> rows, AuthUser user, String ip) {
    if (rows == null || rows.isEmpty()) {
      throw ApiException.badRequest("没有可导入的数据");
    }

    Set<String> seen = events.dedupeKeys();
    int inserted = 0;
    int skipped = 0;
    List<String> errors = new ArrayList<>();

    for (int index = 0; index < rows.size(); index += 1) {
      ImportRow row = rows.get(index);
      int rowNumber = row.rowNumber() == null ? index + 1 : row.rowNumber();
      String label = "第 " + rowNumber + " 行";

      LocalDate date = Texts.parseDate(row.eventDate());
      String name = Texts.clean(row.name(), 100);
      if (date == null) {
        errors.add(label + "：日期无效");
        continue;
      }
      if (name == null) {
        errors.add(label + "：活动名称为空");
        continue;
      }
      String key = date + "|" + Texts.normTitle(name);
      if (!seen.add(key)) {
        skipped += 1;
        continue;
      }

      EventInput data = new EventInput(name, date, Texts.clean(row.location(), 200), Texts.clean(row.chief(), 50),
          Texts.clean(row.hostCamera(), 50), Texts.clean(row.sideCamera(), 50), Texts.clean(row.copywriter(), 50),
          Texts.clean(row.typesetter(), 50), Texts.clean(row.editor(), 50), Texts.clean(row.duty(), 50),
          Texts.clean(row.remark(), 1000));
      events.insert(data, "import", user.id(), clock.now());
      inserted += 1;
    }

    audit.log("ledger", user, "event.import", "event", null,
        "导入大型活动：新增 " + inserted + " 条，跳过重复 " + skipped + " 条"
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

  private Map<String, Object> snapshot(EventView view) {
    return AuditService.snapshot(
        "id", view.id(),
        "name", view.name(),
        "event_date", view.eventDate(),
        "location", view.location(),
        "chief", view.chief(),
        "host_camera", view.hostCamera(),
        "side_camera", view.sideCamera(),
        "copywriter", view.copywriter(),
        "typesetter", view.typesetter(),
        "editor", view.editor(),
        "duty", view.duty(),
        "remark", view.remark(),
        "owner_id", view.ownerId());
  }
}
