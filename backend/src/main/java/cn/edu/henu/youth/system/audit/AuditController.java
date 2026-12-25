package cn.edu.henu.youth.system.audit;

import cn.edu.henu.youth.common.ApiResponse;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.security.AuthInterceptor;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.security.RequireRole;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 统一审计日志查询：
 * - admin 可查询全部模块日志
 * - manager（设备库管）仅可查询 equipment 模块日志
 * - user 返回 403
 */
@RestController
@RequestMapping("/api/v1/system/logs")
@RequireRole({"admin", "manager"})
public class AuditController {

  private final AuditService audit;

  public AuditController(AuditService audit) {
    this.audit = audit;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> list(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      @RequestParam(required = false) String module,
      @RequestParam(required = false, name = "user") String username,
      @RequestParam(required = false) String action,
      @RequestParam(required = false) String entity,
      @RequestParam(required = false, name = "entity_id") Long entityId,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20", name = "page_size") int pageSize) {

    String effectiveModule = user.isAdmin() ? normalizeBlank(module) : "equipment";
    int safePage = Math.max(1, page);
    int safeSize = Math.min(100, Math.max(1, pageSize));

    AuditRepository.QueryFilter filter = new AuditRepository.QueryFilter(
        effectiveModule,
        normalizeBlank(username),
        normalizeBlank(action),
        normalizeBlank(entity),
        entityId,
        Texts.parseDate(from),
        Texts.parseDate(to),
        normalizeBlank(keyword),
        safePage,
        safeSize);

    return ApiResponse.ok(audit.search(filter));
  }

  private String normalizeBlank(String value) {
    if (value == null || value.isBlank() || "all".equalsIgnoreCase(value.trim())) {
      return null;
    }
    return value.trim();
  }
}
