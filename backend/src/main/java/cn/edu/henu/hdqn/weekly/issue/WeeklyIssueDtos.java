package cn.edu.henu.hdqn.weekly.issue;

import java.time.LocalDateTime;

public final class WeeklyIssueDtos {

  private WeeklyIssueDtos() {
  }

  public record IssueView(
      long id,
      String weekLabel,
      String dateRange,
      String titlePreview,
      String status,
      LocalDateTime submitDeadline,
      String introText,
      String outroRed,
      String outroDark,
      String endWord,
      Long creatorId,
      long totalCount,
      long approvedCount,
      long pendingCount,
      long schoolCount,
      long collegeCount,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
  }

  public record IssueInput(
      String weekLabel,
      String dateRange,
      String titlePreview,
      String submitDeadline,
      String introText,
      String outroRed,
      String outroDark,
      String endWord,
      String status) {
  }

  public record StatusInput(String status) {
  }
}
