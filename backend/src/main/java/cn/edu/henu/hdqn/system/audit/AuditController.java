package cn.edu.henu.hdqn.system.audit;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.SystemRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system/logs")
public class AuditController {

  private final AuditService audit;

  public AuditController(AuditService audit) {
    this.audit = audit;
  }

  @GetMapping
  public ApiResponse<AuditLogPageView> list(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      @RequestParam(defaultValue = "admin") String scope,
      @RequestParam(required = false) String systemCode,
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

    String normalizedScope = SystemRegistry.normalizeScope(scope);
    String effectiveSystem;
    if (SystemRegistry.ADMIN.equals(normalizedScope)) {
      if (!user.superAdmin()) {
        throw ApiException.forbidden("仅总系统管理员可查看全平台审计日志");
      }
      effectiveSystem = normalizeBlank(systemCode);
    } else if (SystemRegistry.LEDGER.equals(normalizedScope)) {
      if (!user.isLedgerAdmin()) {
        throw ApiException.forbidden("仅工作台账管理员可查看台账审计日志");
      }
      effectiveSystem = SystemRegistry.LEDGER;
    } else if (SystemRegistry.EQUIPMENT.equals(normalizedScope)) {
      if (!user.canManageEquipment()) {
        throw ApiException.forbidden("仅设备管理员或设备库管可查看设备审计日志");
      }
      effectiveSystem = SystemRegistry.EQUIPMENT;
    } else if (SystemRegistry.WEEKLY.equals(normalizedScope)) {
      if (!user.canReviewWeekly()) {
        throw ApiException.forbidden("仅周历管理员或活动审核员可查看周历审计日志");
      }
      effectiveSystem = SystemRegistry.WEEKLY;
    } else {
      throw ApiException.forbidden("无权查看该系统审计日志");
    }

    AuditRepository.QueryFilter filter = new AuditRepository.QueryFilter(
        effectiveSystem,
        normalizeBlank(module),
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
