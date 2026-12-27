package cn.edu.henu.hdqn.security;

import cn.edu.henu.hdqn.common.ApiException;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 多子系统标识与角色注册中心。新增子系统时仅需在此扩展常量与合法角色集。
 */
public final class SystemRegistry {

  public static final String ADMIN = "admin";
  public static final String LEDGER = "ledger";
  public static final String EQUIPMENT = "equipment";
  public static final String WEEKLY = "weekly";
  public static final String ROLE_SUPER_ADMIN = "super_admin";
  public static final String ROLE_ADMIN = "admin";
  public static final String ROLE_MANAGER = "manager";
  public static final String ROLE_MEMBER = "member";
  public static final String ROLE_EDITOR = "editor";
  public static final String ROLE_DEPT_REPORTER = "dept_reporter";
  public static final String ROLE_COLLEGE_REPORTER = "college_reporter";

  public static final List<String> BUSINESS_SYSTEMS = List.of(LEDGER, EQUIPMENT, WEEKLY);

  private static final Set<String> VALID_SCOPES = Set.of(ADMIN, LEDGER, EQUIPMENT, WEEKLY);

  private static final Map<String, Set<String>> VALID_ROLES = Map.of(
      LEDGER, Set.of(ROLE_ADMIN, ROLE_MEMBER),
      EQUIPMENT, Set.of(ROLE_ADMIN, ROLE_MANAGER, ROLE_MEMBER),
      WEEKLY, Set.of(ROLE_ADMIN, ROLE_EDITOR, ROLE_DEPT_REPORTER, ROLE_COLLEGE_REPORTER));

  private static final Map<String, String> SYSTEM_LABELS = Map.of(
      ADMIN, "平台总控台",
      LEDGER, "工作台账",
      EQUIPMENT, "设备管家",
      WEEKLY, "团团周历");

  private SystemRegistry() {
  }

  public static String normalizeScope(String scope) {
    if (scope == null || scope.isBlank()) {
      return ADMIN;
    }
    String value = scope.trim().toLowerCase();
    if (!VALID_SCOPES.contains(value)) {
      throw ApiException.badRequest("不支持的系统域：" + scope);
    }
    return value;
  }

  public static String normalizeBusinessSystem(String systemCode) {
    String value = systemCode == null ? "" : systemCode.trim().toLowerCase();
    if (!VALID_ROLES.containsKey(value)) {
      throw ApiException.badRequest("不支持的业务子系统：" + systemCode);
    }
    return value;
  }

  public static String normalizeRole(String systemCode, String role) {
    String sys = normalizeBusinessSystem(systemCode);
    String fallback = WEEKLY.equals(sys) ? ROLE_DEPT_REPORTER : ROLE_MEMBER;
    String value = role == null || role.isBlank() ? fallback : role.trim().toLowerCase();
    if (!VALID_ROLES.get(sys).contains(value)) {
      throw ApiException.badRequest("子系统「" + systemLabel(sys) + "」不支持角色：" + role);
    }
    return value;
  }

  public static String systemLabel(String systemCode) {
    return SYSTEM_LABELS.getOrDefault(systemCode == null ? "" : systemCode.trim().toLowerCase(), systemCode);
  }

  public static String roleLabel(String systemCode, String role) {
    if (ROLE_SUPER_ADMIN.equals(role)) {
      return "总系统管理员";
    }
    if (LEDGER.equals(systemCode)) {
      return switch (role == null ? "" : role) {
        case ROLE_ADMIN -> "台账管理员";
        case ROLE_MEMBER -> "台账成员";
        default -> role == null ? "" : role;
      };
    }
    if (EQUIPMENT.equals(systemCode)) {
      return switch (role == null ? "" : role) {
        case ROLE_ADMIN -> "设备管理员";
        case ROLE_MANAGER -> "设备库管";
        case ROLE_MEMBER -> "设备成员";
        default -> role == null ? "" : role;
      };
    }
    if (WEEKLY.equals(systemCode)) {
      return switch (role == null ? "" : role) {
        case ROLE_ADMIN -> "周历管理员";
        case ROLE_EDITOR -> "审核排版员";
        case ROLE_DEPT_REPORTER -> "校级部门填报员";
        case ROLE_COLLEGE_REPORTER -> "院级学院填报员";
        default -> role == null ? "" : role;
      };
    }
    return switch (role == null ? "" : role) {
      case ROLE_ADMIN -> "管理员";
      case ROLE_MANAGER -> "库管";
      case ROLE_EDITOR -> "审核排版员";
      case ROLE_DEPT_REPORTER -> "校级部门填报员";
      case ROLE_COLLEGE_REPORTER -> "院级学院填报员";
      case ROLE_MEMBER -> "普通成员";
      default -> role == null ? "" : role;
    };
  }
}
