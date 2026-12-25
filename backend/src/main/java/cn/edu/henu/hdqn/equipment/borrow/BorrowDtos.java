package cn.edu.henu.hdqn.equipment.borrow;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class BorrowDtos {

  private BorrowDtos() {
  }

  public record BorrowView(
      long id,
      long deviceId,
      String deviceCode,
      String deviceName,
      String deviceModel,
      long applicantId,
      String applicantName,
      Long departmentId,
      String departmentName,
      String purpose,
      LocalDate borrowDate,
      LocalDate expectedReturnDate,
      LocalDate actualReturnDate,
      String status,
      Long approverId,
      String approverName,
      String conditionIn,
      String note,
      String rejectReason,
      String returnNote,
      boolean overdue,
      long overdueDays,
      LocalDateTime createdAt) {
  }

  public record BorrowRaw(
      long id,
      long deviceId,
      long applicantId,
      String applicantName,
      LocalDate expectedReturnDate,
      LocalDate actualReturnDate,
      String status) {
  }

  public record BorrowCreateResult(long id, String status, boolean autoApproved) {
  }

  public record BorrowReturnResult(String conditionIn) {
  }
}
