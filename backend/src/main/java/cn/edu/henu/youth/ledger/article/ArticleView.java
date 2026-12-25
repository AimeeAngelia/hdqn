package cn.edu.henu.youth.ledger.article;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record ArticleView(
    long id,
    String title,
    String status,
    String url,
    String publisher,
    String typesetter,
    String copywriter,
    String photographer,
    String source,
    LocalDate publishDate,
    Long planId,
    String remark,
    Long ownerId,
    String ownerName,
    String ownerUsername,
    String planTitle,
    LocalDate planDate,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {
}
