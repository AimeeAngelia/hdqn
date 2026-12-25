package cn.edu.henu.youth.system.audit;

import java.time.LocalDateTime;

public record AuditLogView(
    long id,
    String module,
    Long userId,
    String username,
    String displayName,
    String role,
    String action,
    String entity,
    Long entityId,
    String summary,
    Object detail,
    String ip,
    LocalDateTime createdAt) {
}
