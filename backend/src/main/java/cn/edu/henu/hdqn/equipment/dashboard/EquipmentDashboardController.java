package cn.edu.henu.hdqn.equipment.dashboard;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.equipment.borrow.BorrowRepository;
import cn.edu.henu.hdqn.equipment.device.DeviceDtos;
import cn.edu.henu.hdqn.equipment.device.DeviceRepository;
import cn.edu.henu.hdqn.equipment.repair.RepairRepository;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditLogView;
import cn.edu.henu.hdqn.system.audit.AuditService;
import cn.edu.henu.hdqn.system.user.UserRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/equipment/dashboard")
@RequireSystem(SystemRegistry.EQUIPMENT)
public class EquipmentDashboardController {

  private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MM-dd");

  public record Totals(
      long devices,
      long available,
      long borrowed,
      long repair,
      long retired,
      long users,
      long pendingBorrows,
      long overdue,
      long repairing) {
  }

  public record TrendPoint(String date, long borrows, long returns) {
  }

  public record EquipmentDashboardView(
      Totals totals,
      List<TrendPoint> trend,
      List<DeviceRepository.CategoryCount> categoryDist,
      List<BorrowRepository.OverdueItem> overdueList,
      List<BorrowRepository.RecentBorrowItem> recentBorrows,
      List<AuditLogView> recentLogs) {
  }

  private final DeviceRepository devices;
  private final BorrowRepository borrows;
  private final RepairRepository repairs;
  private final UserRepository users;
  private final AuditService audit;
  private final ClockService clock;

  public EquipmentDashboardController(DeviceRepository devices, BorrowRepository borrows, RepairRepository repairs,
      UserRepository users, AuditService audit, ClockService clock) {
    this.devices = devices;
    this.borrows = borrows;
    this.repairs = repairs;
    this.users = users;
    this.audit = audit;
    this.clock = clock;
  }

  @GetMapping
  public ApiResponse<EquipmentDashboardView> stats(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    Long applicantId = user.canManageEquipment() ? null : user.id();
    LocalDate today = clock.today();
    LocalDate since = today.minusDays(13);

    DeviceDtos.DeviceStatusCounts counts = devices.statusCounts();
    Totals totals = new Totals(
        devices.total(),
        counts.available(),
        counts.borrowed(),
        counts.repair(),
        counts.retired(),
        users.countActiveBySystem(SystemRegistry.EQUIPMENT),
        borrows.countPending(applicantId),
        borrows.countOverdue(applicantId),
        repairs.countOpen());

    Map<LocalDate, Long> borrowCounter = new HashMap<>();
    for (LocalDate d : borrows.borrowDatesSince(since)) {
      borrowCounter.merge(d, 1L, Long::sum);
    }
    Map<LocalDate, Long> returnCounter = new HashMap<>();
    for (LocalDate d : borrows.returnDatesSince(since)) {
      returnCounter.merge(d, 1L, Long::sum);
    }

    List<TrendPoint> trend = new ArrayList<>();
    for (int i = 13; i >= 0; i -= 1) {
      LocalDate day = today.minusDays(i);
      trend.add(new TrendPoint(day.format(SHORT_DATE),
          borrowCounter.getOrDefault(day, 0L),
          returnCounter.getOrDefault(day, 0L)));
    }

    return ApiResponse.ok(new EquipmentDashboardView(
        totals,
        trend,
        devices.categoryDistribution(),
        borrows.overdueList(applicantId, 8),
        borrows.recent(applicantId, 6),
        user.canManageEquipment() ? audit.recentBySystem(SystemRegistry.EQUIPMENT, 10) : List.of()));
  }
}
