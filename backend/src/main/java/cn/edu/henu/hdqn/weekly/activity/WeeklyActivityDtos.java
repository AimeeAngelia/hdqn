package cn.edu.henu.hdqn.weekly.activity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class WeeklyActivityDtos {

  private WeeklyActivityDtos() {
  }

  public record SpeakerItem(String name, String title, String bio) {
  }

  public record PosterItem(long fileId, String url, String orientation, boolean allowArticleUse) {
  }

  public record ActivityView(
      long id,
      long issueId,
      String issueLabel,
      String level,
      Long unitId,
      String unitName,
      String jointUnits,
      String title,
      String theme,
      LocalDate activityDate,
      LocalDate endDate,
      String startTime,
      String endTime,
      String timeNote,
      String formattedTime,
      List<String> campuses,
      String locationDetail,
      String hostUnit,
      String organizerUnit,
      String coOrganizerUnit,
      String highlights,
      boolean hasSpeaker,
      List<SpeakerItem> speakers,
      List<String> audienceTags,
      String audienceDetail,
      String signupMode,
      String signupChannel,
      String signupDeadline,
      Long signupQrFileId,
      String signupQrUrl,
      List<PosterItem> posters,
      String contactName,
      String contactPhone,
      String extraNote,
      String status,
      String reviewComment,
      Long reviewerId,
      String reviewerName,
      LocalDateTime reviewedAt,
      int sortOrder,
      long ownerId,
      String ownerName,
      String ownerUsername,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
  }

  public record ActivityInput(
      Long issueId,
      String level,
      Long unitId,
      String unitName,
      String jointUnits,
      String title,
      String theme,
      String activityDate,
      String endDate,
      String startTime,
      String endTime,
      String timeNote,
      List<String> campuses,
      String locationDetail,
      String hostUnit,
      String organizerUnit,
      String coOrganizerUnit,
      String highlights,
      Boolean hasSpeaker,
      List<SpeakerItem> speakers,
      List<String> audienceTags,
      String audienceDetail,
      String signupMode,
      String signupChannel,
      String signupDeadline,
      Long signupQrFileId,
      List<PosterItem> posters,
      String contactName,
      String contactPhone,
      String extraNote,
      Boolean saveAsDraft) {
  }

  public record ReviewInput(String action, String reviewComment) {
  }

  public record ReorderInput(long issueId, List<Long> orderedIds) {
  }

  public record BatchImportInput(long issueId, List<ActivityInput> items) {
  }

  public record BatchImportResult(int inserted, int skipped, List<String> errors) {
  }

  public record ExportQueryInput(
      List<Long> issueIds,
      List<String> levels,
      List<Long> unitIds,
      List<String> unitNames,
      List<String> statuses,
      List<String> campuses,
      Boolean campusMatchAll,
      String dateFrom,
      String dateTo,
      List<String> signupModes,
      Boolean hasSpeaker,
      Boolean hasPoster,
      String audienceKeyword,
      String keyword,
      String sortBy) {
  }
}
