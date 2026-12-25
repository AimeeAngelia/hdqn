package cn.edu.henu.hdqn.system.audit;

import java.util.List;

public record AuditLogPageView(
    List<AuditLogView> items,
    long total,
    int page,
    int pageSize,
    List<String> users) {
}
