package cn.edu.henu.youth.ledger.event;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record EventView(
    long id,
    String name,
    LocalDate eventDate,
    String location,
    String chief,
    String hostCamera,
    String sideCamera,
    String copywriter,
    String typesetter,
    String editor,
    String duty,
    String remark,
    String source,
    Long ownerId,
    String ownerName,
    String ownerUsername,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {
}
