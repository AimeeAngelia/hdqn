package cn.edu.henu.hdqn.security;

import java.time.LocalDateTime;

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
