package cn.edu.henu.hdqn.system.user;

import java.time.LocalDateTime;
import java.util.Map;

public record UserView(
    long id,
    String username,
    String displayName,
    boolean superAdmin,
    Map<String, String> systemRoles,
    String currentScopeRole,
    boolean sharedAcrossSystems,
    Long departmentId,
    String departmentName,
    String defaultUnitType,
    Long defaultUnitId,
    String defaultUnitName,
    String phone,
    boolean active,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {
}
