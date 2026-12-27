package cn.edu.henu.hdqn.system.catalog;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditLogView;
import cn.edu.henu.hdqn.system.audit.AuditService;
import cn.edu.henu.hdqn.system.settings.PlatformSettingsService;
import cn.edu.henu.hdqn.system.user.UserRepository;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system")
public class SystemCatalogController {

  public record SystemSummaryView(
      String code,
      String name,
      String description,
      long memberCount,
      long adminCount) {
  }

  public record PlatformOverviewView(
      long totalUsers,
      long activeUsers,
      long superAdmins,
      List<SystemSummaryView> systems,
      List<AuditLogView> recentLogs) {
  }

  private final SystemCatalogRepository catalog;
  private final UserRepository users;
  private final AuditService audit;
  private final PlatformSettingsService settings;

  public SystemCatalogController(SystemCatalogRepository catalog, UserRepository users, AuditService audit,
      PlatformSettingsService settings) {
    this.catalog = catalog;
    this.users = users;
    this.audit = audit;
    this.settings = settings;
  }

  @GetMapping("/catalog")
  public ApiResponse<List<SystemCatalogRepository.SystemInfoView>> catalog() {
    return ApiResponse.ok(catalog.listEnabled());
  }

  @GetMapping("/semester")
  public ApiResponse<PlatformSettingsService.SemesterStatusView> semester() {
    return ApiResponse.ok(settings.getSemesterStatus());
  }

  @GetMapping("/overview")
  @RequireSystem(SystemRegistry.ADMIN)
  public ApiResponse<PlatformOverviewView> overview() {
    List<SystemSummaryView> summaries = catalog.listEnabled().stream()
        .map(sys -> new SystemSummaryView(
            sys.code(),
            sys.name(),
            sys.description(),
            users.countActiveBySystem(sys.code()),
            users.countActiveSystemAdmins(sys.code())))
        .toList();

    return ApiResponse.ok(new PlatformOverviewView(
        users.countAll(),
        users.countActive(),
        users.countActiveSuperAdmins(),
        summaries,
        audit.recentAll(12)));
  }
}
