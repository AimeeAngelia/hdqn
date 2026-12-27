package cn.edu.henu.hdqn.system.user;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.common.SqlErrors;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.PasswordService;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

  public record UserInput(
      String username,
      String displayName,
      String password,
      Boolean superAdmin,
      Map<String, String> systemRoles,
      String role,
      Long departmentId,
      String defaultUnitType,
      Long defaultUnitId,
      String phone,
      Boolean active) {
  }

  public record BindInput(String username, String role, String defaultUnitType, Long defaultUnitId) {
  }

  private final UserRepository users;
  private final PasswordService passwords;
  private final AuditService audit;
  private final ClockService clock;

  public UserService(UserRepository users, PasswordService passwords, AuditService audit, ClockService clock) {
    this.users = users;
    this.passwords = passwords;
    this.audit = audit;
    this.clock = clock;
  }

  public List<UserView> list(String rawScope, String keyword, String role, Long departmentId, Boolean active,
      AuthUser operator) {
    String scope = requireManageScope(rawScope, operator);
    return users.listByScope(scope, keyword, role, departmentId, active);
  }

  @Transactional
  public UserView create(String rawScope, UserInput input, AuthUser operator, String ip) {
    String scope = requireManageScope(rawScope, operator);
    String username = Texts.clean(input.username(), 64);
    if (username == null || !username.matches("^[a-zA-Z0-9_.-]{3,32}$")) {
      throw ApiException.badRequest("用户名需为 3~32 位字母、数字、下划线或点");
    }
    if (users.existsByUsername(username)) {
      throw ApiException.conflict("用户名「" + username + "」已存在，子系统管理员可直接点击「添加已有人员」绑定");
    }
    String displayName = Texts.clean(input.displayName(), 64);
    if (displayName == null) {
      throw ApiException.badRequest("请填写姓名");
    }
    String password = input.password() == null ? "" : input.password();
    if (password.length() < 6) {
      throw ApiException.badRequest("初始口令至少 6 位");
    }
    boolean active = input.active() == null || input.active();
    String phone = Texts.clean(input.phone(), 32);

    boolean isGlobal = SystemRegistry.ADMIN.equals(scope);
    boolean superAdmin = isGlobal && Boolean.TRUE.equals(input.superAdmin());
    Map<String, String> roles;
    if (isGlobal) {
      roles = sanitizeRolesMap(input.systemRoles());
      if (!superAdmin && roles.isEmpty()) {
        throw ApiException.badRequest("请至少为该账号分配一个子系统角色，或设为总系统管理员");
      }
    } else {
      String role = SystemRegistry.normalizeRole(scope, input.role());
      roles = Map.of(scope, role);
    }

    String unitType = normalizeUnitType(input.defaultUnitType(), input.defaultUnitId());
    Long unitId = unitType == null ? null : input.defaultUnitId();
    long id = users.insert(username, displayName, passwords.encode(password), superAdmin,
        input.departmentId(), unitType, unitId, phone, active, roles, clock.now());
    UserView created = users.findViewById(id, scope);
    audit.log(scope, "system", operator, "user.create", "user", id,
        "新增用户「" + username + "」（" + displayName + "，" + describeGrant(superAdmin, roles) + "）",
        AuditService.snapshot("username", username, "displayName", displayName,
            "superAdmin", superAdmin, "systemRoles", roles, "active", active), ip);
    return created;
  }

  @Transactional
  public UserView bind(String rawScope, BindInput input, AuthUser operator, String ip) {
    String scope = requireBusinessManageScope(rawScope, operator);
    String username = Texts.clean(input == null ? null : input.username(), 64);
    if (username == null) {
      throw ApiException.badRequest("请输入要添加的用户名");
    }
    String role = SystemRegistry.normalizeRole(scope, input == null ? null : input.role());
    AuthUser target = users.findAuthByUsername(username)
        .orElseThrow(() -> ApiException.notFound("未找到用户「" + username + "」，请确认用户名或新建账号"));
    if (target.superAdmin()) {
      throw ApiException.conflict("该账号为总系统管理员，已天生拥有全部子系统权限");
    }
    if (target.systemRoles().containsKey(scope)) {
      throw ApiException.conflict("用户「" + username + "」已在当前子系统中");
    }

    users.upsertSystemRole(target.id(), scope, role, clock.now());
    if (SystemRegistry.WEEKLY.equals(scope) && input != null && input.defaultUnitId() != null) {
      String unitType = normalizeUnitType(input.defaultUnitType(), input.defaultUnitId());
      if (unitType != null) {
        users.updateDefaultUnit(target.id(), unitType, input.defaultUnitId(), clock.now());
      }
    }
    audit.log(scope, "system", operator, "user.bind", "user", target.id(),
        "将已有人员「" + username + "」加入" + SystemRegistry.systemLabel(scope)
            + "（角色：" + SystemRegistry.roleLabel(scope, role) + "）",
        AuditService.snapshot("systemCode", scope, "role", role), ip);
    return users.findViewById(target.id(), scope);
  }

  @Transactional
  public void unbind(String rawScope, long id, AuthUser operator, String ip) {
    String scope = requireBusinessManageScope(rawScope, operator);
    AuthUser target = users.findAuthById(id)
        .orElseThrow(() -> ApiException.notFound("用户不存在"));
    if (target.superAdmin()) {
      throw ApiException.forbidden("不能将总系统管理员移出子系统");
    }
    String currentRole = target.systemRoles().get(scope);
    if (currentRole == null) {
      throw ApiException.notFound("该用户不在当前子系统中");
    }
    if (id == operator.id()) {
      throw ApiException.conflict("不能将当前登录账号移出当前子系统");
    }
    if (!operator.superAdmin() && SystemRegistry.ROLE_ADMIN.equals(currentRole) && target.active()
        && users.countActiveSystemAdmins(scope) <= 1) {
      throw ApiException.conflict("当前子系统需至少保留一名启用状态的管理员");
    }

    users.deleteSystemRole(id, scope);
    audit.log(scope, "system", operator, "user.unbind", "user", id,
        "将用户「" + target.username() + "」移出" + SystemRegistry.systemLabel(scope),
        AuditService.snapshot("systemCode", scope, "previousRole", currentRole), ip);
  }

  @Transactional
  public UserView update(String rawScope, long id, UserInput input, AuthUser operator, String ip) {
    String scope = requireManageScope(rawScope, operator);
    AuthUser existing = users.findAuthById(id)
        .orElseThrow(() -> ApiException.notFound("用户不存在"));

    boolean isGlobal = SystemRegistry.ADMIN.equals(scope);
    List<String> changes = new ArrayList<>();

    if (isGlobal) {
      String displayName = Texts.clean(input.displayName(), 64);
      if (displayName == null) {
        throw ApiException.badRequest("请填写姓名");
      }
      boolean superAdmin = input.superAdmin() == null ? existing.superAdmin() : input.superAdmin();
      boolean active = input.active() == null ? existing.active() : input.active();
      String phone = Texts.clean(input.phone(), 32);
      Map<String, String> roles = input.systemRoles() == null
          ? new LinkedHashMap<>(existing.systemRoles())
          : sanitizeRolesMap(input.systemRoles());

      if (!superAdmin && roles.isEmpty()) {
        throw ApiException.badRequest("非总系统管理员需至少绑定一个子系统角色");
      }
      if (id == operator.id()) {
        if (!active) {
          throw ApiException.conflict("不能停用当前登录的总系统管理员账号");
        }
        if (!superAdmin) {
          throw ApiException.conflict("不能取消当前登录账号的总系统管理员权限");
        }
      }
      if (existing.superAdmin() && existing.active() && (!superAdmin || !active)
          && users.countActiveSuperAdmins() <= 1) {
        throw ApiException.conflict("平台需至少保留一个启用状态的总系统管理员");
      }

      String unitType = input.defaultUnitType() == null && input.defaultUnitId() == null
          ? existing.defaultUnitType()
          : normalizeUnitType(input.defaultUnitType(), input.defaultUnitId());
      Long unitId = input.defaultUnitType() == null && input.defaultUnitId() == null
          ? existing.defaultUnitId()
          : (unitType == null ? null : input.defaultUnitId());
      users.update(id, displayName, superAdmin, input.departmentId(), unitType, unitId, phone, active, clock.now());
      if (input.systemRoles() != null) {
        users.replaceSystemRoles(id, roles, clock.now());
      }
      boolean passwordReset = maybeResetPassword(id, input.password());
      AuditService.addChange(changes, "姓名", existing.displayName(), displayName);
      AuditService.addChange(changes, "总管", existing.superAdmin() ? "是" : "否", superAdmin ? "是" : "否");
      AuditService.addChange(changes, "子系统权限", describeRoles(existing.systemRoles()), describeRoles(roles));
      AuditService.addChange(changes, "状态", existing.active() ? "启用" : "停用", active ? "启用" : "停用");
      AuditService.addChange(changes, "手机", existing.phone(), phone);
      if (passwordReset) {
        changes.add("已重置口令");
      }
      audit.log(scope, "system", operator, "user.update", "user", id,
          "修改用户「" + existing.username() + "」" + (changes.isEmpty() ? "" : "：" + AuditService.join(changes)),
          AuditService.snapshot("superAdmin", superAdmin, "systemRoles", roles,
              "active", active, "passwordReset", passwordReset), ip);
      return users.findViewById(id, scope);
    }

    // 子系统管理员视角
    if (existing.superAdmin()) {
      throw ApiException.forbidden("无权修改总系统管理员账号");
    }
    String existingRole = existing.systemRoles().get(scope);
    if (existingRole == null) {
      throw ApiException.notFound("该用户不在当前子系统中");
    }
    String newRole = (input.role() == null || input.role().isBlank())
        ? existingRole
        : SystemRegistry.normalizeRole(scope, input.role());
    boolean shared = existing.systemRoles().size() > 1;

    if (id == operator.id() && !operator.superAdmin()) {
      if (input.active() != null && !input.active()) {
        throw ApiException.conflict("不能停用当前登录账号");
      }
      if (!SystemRegistry.ROLE_ADMIN.equals(newRole)) {
        throw ApiException.conflict("不能降低当前登录管理员在本系统的权限");
      }
    }
    if (!operator.superAdmin() && SystemRegistry.ROLE_ADMIN.equals(existingRole) && existing.active()
        && (!SystemRegistry.ROLE_ADMIN.equals(newRole) || Boolean.FALSE.equals(input.active()))
        && users.countActiveSystemAdmins(scope) <= 1) {
      throw ApiException.conflict("当前子系统需至少保留一名启用状态的管理员");
    }

    if (shared) {
      if ((input.active() != null && input.active() != existing.active())
          || (input.password() != null && !input.password().isEmpty())) {
        throw ApiException.forbidden("该账号同时属于其他子系统，仅可调整本系统角色或移出本系统，全局停用与重置口令请联系总系统管理员");
      }
      if (!existingRole.equals(newRole)) {
        users.upsertSystemRole(id, scope, newRole, clock.now());
        AuditService.addChange(changes, "角色",
            SystemRegistry.roleLabel(scope, existingRole),
            SystemRegistry.roleLabel(scope, newRole));
      }
      if (SystemRegistry.WEEKLY.equals(scope)
          && (input.defaultUnitType() != null || input.defaultUnitId() != null)) {
        String unitType = normalizeUnitType(input.defaultUnitType(), input.defaultUnitId());
        users.updateDefaultUnit(id, unitType, unitType == null ? null : input.defaultUnitId(), clock.now());
      }
      audit.log(scope, "system", operator, "user.update_role", "user", id,
          "调整跨系统用户「" + existing.username() + "」在" + SystemRegistry.systemLabel(scope) + "的角色"
              + (changes.isEmpty() ? "" : "：" + AuditService.join(changes)),
          AuditService.snapshot("systemCode", scope, "role", newRole), ip);
      return users.findViewById(id, scope);
    }

    String displayName = Texts.clean(input.displayName(), 64);
    if (displayName == null) {
      throw ApiException.badRequest("请填写姓名");
    }
    boolean active = input.active() == null ? existing.active() : input.active();
    String phone = Texts.clean(input.phone(), 32);

    String unitType = (input.defaultUnitType() == null && input.defaultUnitId() == null)
        ? existing.defaultUnitType()
        : normalizeUnitType(input.defaultUnitType(), input.defaultUnitId());
    Long unitId = (input.defaultUnitType() == null && input.defaultUnitId() == null)
        ? existing.defaultUnitId()
        : (unitType == null ? null : input.defaultUnitId());
    users.updateProfile(id, displayName, input.departmentId(), unitType, unitId, phone, active, clock.now());
    if (!existingRole.equals(newRole)) {
      users.upsertSystemRole(id, scope, newRole, clock.now());
    }
    boolean passwordReset = maybeResetPassword(id, input.password());
    AuditService.addChange(changes, "姓名", existing.displayName(), displayName);
    AuditService.addChange(changes, "角色",
        SystemRegistry.roleLabel(scope, existingRole),
        SystemRegistry.roleLabel(scope, newRole));
    AuditService.addChange(changes, "状态", existing.active() ? "启用" : "停用", active ? "启用" : "停用");
    AuditService.addChange(changes, "手机", existing.phone(), phone);
    if (passwordReset) {
      changes.add("已重置口令");
    }
    audit.log(scope, "system", operator, "user.update", "user", id,
        "修改用户「" + existing.username() + "」" + (changes.isEmpty() ? "" : "：" + AuditService.join(changes)),
        AuditService.snapshot("systemCode", scope, "role", newRole,
            "active", active, "passwordReset", passwordReset), ip);
    return users.findViewById(id, scope);
  }

  @Transactional
  public void resetPassword(String rawScope, long id, String newPassword, AuthUser operator, String ip) {
    String scope = requireManageScope(rawScope, operator);
    AuthUser existing = users.findAuthById(id)
        .orElseThrow(() -> ApiException.notFound("用户不存在"));

    if (!SystemRegistry.ADMIN.equals(scope)) {
      if (existing.superAdmin()) {
        throw ApiException.forbidden("无权重置总系统管理员口令");
      }
      if (!existing.systemRoles().containsKey(scope)) {
        throw ApiException.notFound("该用户不在当前子系统中");
      }
      if (existing.systemRoles().size() > 1) {
        throw ApiException.forbidden("该账号同时属于其他子系统，重置口令请联系总系统管理员");
      }
    }

    if (newPassword == null || newPassword.length() < 6) {
      throw ApiException.badRequest("新口令至少 6 位");
    }
    users.updatePassword(id, passwords.encode(newPassword), clock.now());
    audit.log(scope, "system", operator, "user.reset_password", "user", id,
        "重置用户「" + existing.username() + "」的登录口令", null, ip);
  }

  @Transactional
  public void delete(String rawScope, long id, AuthUser operator, String ip) {
    String scope = requireManageScope(rawScope, operator);
    AuthUser existing = users.findAuthById(id)
        .orElseThrow(() -> ApiException.notFound("用户不存在"));
    if (id == operator.id()) {
      throw ApiException.conflict("不能删除当前登录账号");
    }

    if (SystemRegistry.ADMIN.equals(scope)) {
      if (existing.superAdmin() && existing.active() && users.countActiveSuperAdmins() <= 1) {
        throw ApiException.conflict("平台需至少保留一个启用状态的总系统管理员");
      }
    } else {
      if (existing.superAdmin()) {
        throw ApiException.forbidden("无权删除总系统管理员账号");
      }
      String currentRole = existing.systemRoles().get(scope);
      if (currentRole == null) {
        throw ApiException.notFound("该用户不在当前子系统中");
      }
      if (existing.systemRoles().size() > 1) {
        throw ApiException.conflict("该账号同时属于其他子系统，请点击「移出本系统」而非删除全局账号");
      }
      if (!operator.superAdmin() && SystemRegistry.ROLE_ADMIN.equals(currentRole) && existing.active()
          && users.countActiveSystemAdmins(scope) <= 1) {
        throw ApiException.conflict("当前子系统需至少保留一名启用状态的管理员");
      }
    }

    try {
      users.delete(id);
    } catch (DataAccessException error) {
      if (SqlErrors.isForeignKeyViolation(error)) {
        throw ApiException.conflict("该用户有关联的台账、借还或维修记录，无法删除，请改为停用");
      }
      throw error;
    }
    audit.log(scope, "system", operator, "user.delete", "user", id,
        "删除用户「" + existing.username() + "」（" + existing.displayName() + "）", null, ip);
  }

  private boolean maybeResetPassword(long id, String password) {
    if (password == null || password.isEmpty()) {
      return false;
    }
    if (password.length() < 6) {
      throw ApiException.badRequest("新口令至少 6 位");
    }
    users.updatePassword(id, passwords.encode(password), clock.now());
    return true;
  }

  private String requireManageScope(String rawScope, AuthUser operator) {
    String scope = SystemRegistry.normalizeScope(rawScope);
    if (SystemRegistry.ADMIN.equals(scope)) {
      if (!operator.superAdmin()) {
        throw ApiException.forbidden("仅总系统管理员可管理全平台账号");
      }
      return scope;
    }
    if (!operator.isSystemAdmin(scope)) {
      throw ApiException.forbidden("仅" + SystemRegistry.systemLabel(scope) + "管理员可管理本系统账号");
    }
    return scope;
  }

  private String requireBusinessManageScope(String rawScope, AuthUser operator) {
    String scope = SystemRegistry.normalizeBusinessSystem(rawScope);
    if (!operator.isSystemAdmin(scope)) {
      throw ApiException.forbidden("仅" + SystemRegistry.systemLabel(scope) + "管理员可管理本系统账号");
    }
    return scope;
  }

  private Map<String, String> sanitizeRolesMap(Map<String, String> raw) {
    Map<String, String> result = new LinkedHashMap<>();
    if (raw == null) {
      return result;
    }
    for (Map.Entry<String, String> entry : raw.entrySet()) {
      if (entry.getValue() == null || entry.getValue().isBlank()) {
        continue;
      }
      String sys = SystemRegistry.normalizeBusinessSystem(entry.getKey());
      String role = SystemRegistry.normalizeRole(sys, entry.getValue());
      result.put(sys, role);
    }
    return result;
  }

  private String describeGrant(boolean superAdmin, Map<String, String> roles) {
    if (superAdmin) {
      return "总系统管理员";
    }
    return describeRoles(roles);
  }

  private String describeRoles(Map<String, String> roles) {
    if (roles == null || roles.isEmpty()) {
      return "无";
    }
    List<String> parts = new ArrayList<>();
    for (Map.Entry<String, String> entry : roles.entrySet()) {
      parts.add(SystemRegistry.roleLabel(entry.getKey(), entry.getValue()));
    }
    return String.join(" / ", parts);
  }

  private String normalizeUnitType(String rawType, Long unitId) {
    if (unitId == null || rawType == null || rawType.isBlank()) {
      return null;
    }
    String type = rawType.trim().toLowerCase();
    if (!"school".equals(type) && !"college".equals(type)) {
      throw ApiException.badRequest("默认填报单位类型仅支持 school 或 college");
    }
    return type;
  }
}
