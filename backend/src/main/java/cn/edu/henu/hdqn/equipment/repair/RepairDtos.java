package cn.edu.henu.hdqn.equipment.repair;

import java.time.LocalDateTime;

public final class RepairDtos {

  private RepairDtos() {
  }

  public record RepairView(
      long id,
      long deviceId,
      String deviceCode,
      String deviceName,
      long reporterId,
      String reporterName,
      String description,
      String status,
      String result,
      LocalDateTime createdAt,
      LocalDateTime resolvedAt) {
  }

  public record RepairRaw(long id, long deviceId, long reporterId, String status) {
  }

  public record RepairCreateResult(long id) {
  }
}
