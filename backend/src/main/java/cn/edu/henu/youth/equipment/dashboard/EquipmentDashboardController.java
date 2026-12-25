package cn.edu.henu.youth.equipment.dashboard;

import cn.edu.henu.youth.common.ApiResponse;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.equipment.borrow.BorrowRepository;
import cn.edu.henu.youth.equipment.device.DeviceRepository;
import cn.edu.henu.youth.equipment.repair.RepairRepository;
import cn.edu.henu.youth.security.AuthInterceptor;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.system.audit.AuditService;
import cn.edu.henu.youth.system.user.UserRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/equipment/dashboard")
public class EquipmentDashboardController {

  private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MM-dd");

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
  public ApiResponse<Map<String, Object>> stats(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    Long applicantId = user.canManageEquipment() ? null : user.id();
    LocalDate today = clock.today();
    LocalDate since = today.minusDays(13);

    Map<String, Long> statusCounts = devices.statusCounts();
    Map<String, Object> totals = new LinkedHashMap<>();
    totals.put("devices", devices.total());
    totals.put("available", statusCounts.getOrDefault("available", 0L));
    totals.put("borrowed", statusCounts.getOrDefault("borrowed", 0L));
    totals.put("repair", statusCounts.getOrDefault("repair", 0L));
    totals.put("retired", statusCounts.getOrDefault("retired", 0L));
    totals.put("users", users.countActive());
    totals.put("pending_borrows", borrows.countPending(applicantId));
    totals.put("overdue", borrows.countOverdue(applicantId));
    totals.put("repairing", repairs.countOpen());

    Map<LocalDate, Long> borrowCounter = new HashMap<>();
    for (LocalDate d : borrows.borrowDatesSince(since)) {
      borrowCounter.merge(d, 1L, Long::sum);
    }
    Map<LocalDate, Long> returnCounter = new HashMap<>();
    for (LocalDate d : borrows.returnDatesSince(since)) {
      returnCounter.merge(d, 1L, Long::sum);
    }

    List<Map<String, Object>> trend = new ArrayList<>();
    for (int i = 13; i >= 0; i -= 1) {
      LocalDate day = today.minusDays(i);
      Map<String, Object> point = new LinkedHashMap<>();
      point.put("date", day.format(SHORT_DATE));
      point.put("borrows", borrowCounter.getOrDefault(day, 0L));
      point.put("returns", returnCounter.getOrDefault(day, 0L));
      trend.add(point);
    }

    Map<String, Object> data = new LinkedHashMap<>();
    data.put("totals", totals);
    data.put("trend", trend);
    data.put("category_dist", devices.categoryDistribution());
    data.put("overdue_list", borrows.overdueList(applicantId, 8));
    data.put("recent_borrows", borrows.recent(applicantId, 6));
    data.put("recent_logs", user.canManageEquipment() ? audit.recentByModule("equipment", 10) : List.of());
    return ApiResponse.ok(data);
  }
}
