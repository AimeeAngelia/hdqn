package cn.edu.henu.hdqn.system.audit;

import java.time.LocalDateTime;

public record AuditLogView(
    long id,
    String systemCode,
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
