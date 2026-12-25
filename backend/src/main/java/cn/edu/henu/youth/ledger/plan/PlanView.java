package cn.edu.henu.youth.ledger.plan;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record PlanView(
    long id,
    LocalDate plannedDate,
    String title,
    String plannedTypesetter,
    String category,
    String remark,
    Long articleId,
    String source,
    Long ownerId,
    String ownerName,
    String ownerUsername,
    String articleStatus,
    String articleUrl,
    String articlePublisher,
    String articleTypesetter,
    LocalDate articlePublishDate,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    String state) {
}
