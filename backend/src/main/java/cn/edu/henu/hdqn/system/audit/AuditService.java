package cn.edu.henu.hdqn.system.audit;

import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.security.AuthUser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

  private static final Logger log = LoggerFactory.getLogger(AuditService.class);

  private final AuditRepository repository;
  private final ObjectMapper mapper;
  private final ClockService clock;

  public AuditService(AuditRepository repository, ObjectMapper mapper, ClockService clock) {
    this.repository = repository;
    this.mapper = mapper;
    this.clock = clock;
  }

  public void log(String systemCode, String module, AuthUser user, String action, String entity, Long entityId,
      String summary, Object detail, String ip) {
    try {
      String detailJson = detail == null ? null : mapper.writeValueAsString(detail);
      Long userId = user == null ? null : user.id();
      String username = user == null ? "anonymous" : user.username();
      String displayName = user == null ? null : user.effectiveName();
      String role = user == null ? null : user.auditRoleFor(systemCode);
      String safeSystem = (systemCode == null || systemCode.isBlank()) ? "admin" : systemCode.trim().toLowerCase();
      String safeSummary = summary == null ? action : (summary.length() > 500 ? summary.substring(0, 500) : summary);
      repository.insert(safeSystem, module, userId, username, displayName, role, action, entity, entityId,
          safeSummary, detailJson, ip, clock.now());
    } catch (JsonProcessingException error) {
      log.warn("审计日志详情序列化失败: {}", error.getMessage());
    } catch (Exception error) {
      log.warn("写入审计日志失败: {}", error.getMessage());
    }
  }

  public AuditLogPageView search(AuditRepository.QueryFilter filter) {
    long total = repository.count(filter);
    List<AuditLogView> items = repository.list(filter);
    return new AuditLogPageView(items, total, filter.page(), filter.pageSize(),
        repository.distinctUsers(filter.systemCode(), filter.module()));
  }

  public List<AuditLogView> recentAll(int limit) {
    return repository.recentAll(limit);
  }

  public List<AuditLogView> recentBySystem(String systemCode, int limit) {
    return repository.recentBySystem(systemCode, limit);
  }

  public List<AuditLogView> listByEntity(String entity, long entityId, int limit) {
    return repository.listByEntity(entity, entityId, limit);
  }

  public static String articleStatusLabel(String status) {
    return Texts.ARTICLE_STATUS_LABEL.getOrDefault(status, status == null ? "" : status);
  }

  public static void addChange(List<String> changes, String label, Object before, Object after) {
    String left = formatValue(before);
    String right = formatValue(after);
    if (!Objects.equals(left, right)) {
      changes.add(label + "：" + left + " → " + right);
    }
  }

  public static String join(List<String> changes) {
    return String.join("；", changes);
  }

  public static Map<String, Object> snapshot(Object... pairs) {
    Map<String, Object> map = new LinkedHashMap<>();
    for (int i = 0; i + 1 < pairs.length; i += 2) {
      map.put(String.valueOf(pairs[i]), pairs[i + 1]);
    }
    return map;
  }

  private static String formatValue(Object value) {
    if (value == null) {
      return "空";
    }
    String text = String.valueOf(value).trim();
    return text.isEmpty() ? "空" : text;
  }
}
