package cn.edu.henu.hdqn.equipment.device;

import cn.edu.henu.hdqn.equipment.borrow.BorrowDtos.BorrowView;
import cn.edu.henu.hdqn.equipment.repair.RepairDtos.RepairView;
import cn.edu.henu.hdqn.system.audit.AuditLogView;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class DeviceDtos {

  private DeviceDtos() {
  }

  public record DeviceView(
      long id,
      String code,
      String name,
      String model,
      String spec,
      Long categoryId,
      String categoryName,
      Long locationId,
      String locationName,
      String status,
      String owner,
      LocalDate purchaseDate,
      BigDecimal price,
      String supplier,
      String note,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
  }

  public record DeviceOptionView(long id, String code, String name, String model, String status) {
  }

  public record DeviceStatusCounts(long available, long borrowed, long repair, long retired) {
  }

  public record DeviceDetailView(
      DeviceView device,
      List<BorrowView> borrows,
      List<RepairView> repairs,
      List<AuditLogView> logs) {
  }

  public record ImportResult(int inserted, int skipped) {
  }
}
