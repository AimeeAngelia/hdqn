package cn.edu.henu.hdqn.system.audit;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.RequireRole;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system/logs")
@RequireRole({"admin", "manager"})
public class AuditController {

  private final AuditService audit;

  public AuditController(AuditService audit) {
    this.audit = audit;
  }

  @GetMapping
  public ApiResponse<AuditLogPageView> list(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      @RequestParam(required = false) String module,
      @RequestParam(required = false) String userFilter,
      @RequestParam(required = false) String action,
      @RequestParam(required = false) String entity,
      @RequestParam(required = false) Long entityId,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {

    String effectiveModule = user.isAdmin() ? normalizeBlank(module) : "equipment";
    AuditRepository.QueryFilter filter = new AuditRepository.QueryFilter(
        effectiveModule,
        normalizeBlank(userFilter),
        normalizeBlank(action),
        normalizeBlank(entity),
        entityId,
        Texts.parseDate(from),
        Texts.parseDate(to),
        normalizeBlank(keyword),
        Math.max(1, page),
        Math.min(100, Math.max(1, pageSize)));

    return ApiResponse.ok(audit.search(filter));
  }

  private String normalizeBlank(String value) {
    if (value == null || value.isBlank() || "all".equalsIgnoreCase(value.trim())) {
      return null;
    }
    return value.trim();
  }
}
