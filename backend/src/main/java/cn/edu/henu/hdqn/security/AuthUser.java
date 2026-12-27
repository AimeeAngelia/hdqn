package cn.edu.henu.hdqn.security;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record AuthUser(
    long id,
    String username,
    String displayName,
    boolean superAdmin,
    Map<String, String> systemRoles,
    Long departmentId,
    String defaultUnitType,
    Long defaultUnitId,
    String phone,
    boolean active,
    LocalDateTime createdAt,
    String passwordHash) {

  public AuthUser {
    systemRoles = systemRoles == null
        ? Map.of()
        : Collections.unmodifiableMap(new LinkedHashMap<>(systemRoles));
  }

  public boolean hasSystemAccess(String systemCode) {
    if (superAdmin) {
      return true;
    }
    if (SystemRegistry.ADMIN.equals(systemCode)) {
      return false;
    }
    return systemRoles.containsKey(systemCode);
  }

  public String roleIn(String systemCode) {
    if (superAdmin) {
      return SystemRegistry.ADMIN.equals(systemCode)
          ? SystemRegistry.ROLE_SUPER_ADMIN
          : SystemRegistry.ROLE_ADMIN;
    }
    return systemRoles.get(systemCode);
  }

  public boolean isSystemAdmin(String systemCode) {
    if (superAdmin) {
      return true;
    }
    return SystemRegistry.ROLE_ADMIN.equals(systemRoles.get(systemCode));
  }

  public boolean hasAnyRoleIn(String systemCode, String... allowedRoles) {
    if (superAdmin) {
      return true;
    }
    String current = systemRoles.get(systemCode);
    if (current == null) {
      return false;
    }
    for (String role : allowedRoles) {
      if (current.equals(role)) {
        return true;
      }
    }
    return false;
  }

  public boolean isLedgerAdmin() {
    return isSystemAdmin(SystemRegistry.LEDGER);
  }

  public boolean isEquipmentAdmin() {
    return isSystemAdmin(SystemRegistry.EQUIPMENT);
  }

  public boolean canManageEquipment() {
    return hasAnyRoleIn(SystemRegistry.EQUIPMENT, SystemRegistry.ROLE_ADMIN, SystemRegistry.ROLE_MANAGER);
  }

  public boolean isWeeklyAdmin() {
    return isSystemAdmin(SystemRegistry.WEEKLY);
  }

  public boolean canReviewWeekly() {
    return hasAnyRoleIn(SystemRegistry.WEEKLY, SystemRegistry.ROLE_ADMIN, SystemRegistry.ROLE_EDITOR);
  }

  public boolean isWeeklyDeptReporter() {
    return !superAdmin && SystemRegistry.ROLE_DEPT_REPORTER.equals(systemRoles.get(SystemRegistry.WEEKLY));
  }

  public boolean isWeeklyCollegeReporter() {
    return !superAdmin && SystemRegistry.ROLE_COLLEGE_REPORTER.equals(systemRoles.get(SystemRegistry.WEEKLY));
  }

  public List<String> accessibleSystems() {
    List<String> list = new ArrayList<>();
    if (superAdmin) {
      list.add(SystemRegistry.ADMIN);
      list.addAll(SystemRegistry.BUSINESS_SYSTEMS);
      return list;
    }
    for (String code : SystemRegistry.BUSINESS_SYSTEMS) {
      if (systemRoles.containsKey(code)) {
        list.add(code);
      }
    }
    return list;
  }

  public String primarySystemCode() {
    if (superAdmin) {
      return SystemRegistry.ADMIN;
    }
    List<String> systems = accessibleSystems();
    return systems.size() == 1 ? systems.get(0) : SystemRegistry.ADMIN;
  }

  public String auditRoleFor(String systemCode) {
    if (superAdmin) {
      return SystemRegistry.ROLE_SUPER_ADMIN;
    }
    String role = systemRoles.get(systemCode);
    if (role != null) {
      return role;
    }
    return systemRoles.isEmpty() ? SystemRegistry.ROLE_MEMBER : systemRoles.values().iterator().next();
  }

  public String effectiveName() {
    return (displayName == null || displayName.isBlank()) ? username : displayName;
  }

  public PublicView toPublic() {
    return new PublicView(
        id,
        username,
        displayName,
        superAdmin,
        systemRoles,
        accessibleSystems(),
        departmentId,
        defaultUnitType,
        defaultUnitId,
        phone,
        active,
        createdAt);
  }

  public record PublicView(
      long id,
      String username,
      String displayName,
      boolean superAdmin,
      Map<String, String> systemRoles,
      List<String> accessibleSystems,
      Long departmentId,
      String defaultUnitType,
      Long defaultUnitId,
      String phone,
      boolean active,
      LocalDateTime createdAt) {
  }
}
