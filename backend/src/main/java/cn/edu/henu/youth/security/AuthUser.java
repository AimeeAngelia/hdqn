package cn.edu.henu.youth.security;

import java.time.LocalDateTime;

/**
 * 统一登录用户模型（三角色：admin 管理员 / manager 设备库管 / user 普通用户）。
 */
public record AuthUser(
    long id,
    String username,
    String displayName,
    String role,
    Long departmentId,
    String phone,
    boolean active,
    LocalDateTime createdAt,
    String passwordHash) {

  public boolean isAdmin() {
    return "admin".equals(role);
  }

  public boolean isManager() {
    return "manager".equals(role);
  }

  public boolean canManageEquipment() {
    return isAdmin() || isManager();
  }

  public String effectiveName() {
    return (displayName == null || displayName.isBlank()) ? username : displayName;
  }

  public PublicView toPublic() {
    return new PublicView(id, username, displayName, role, departmentId, phone, active, createdAt);
  }

  public record PublicView(
      long id,
      String username,
      String displayName,
      String role,
      Long departmentId,
      String phone,
      boolean active,
      LocalDateTime createdAt) {
  }
}
