package cn.edu.henu.youth.system.user;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.common.SqlErrors;
import cn.edu.henu.youth.common.Texts;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.security.PasswordService;
import cn.edu.henu.youth.system.audit.AuditService;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

  public record UserInput(
      String username,
      String displayName,
      String password,
      String role,
      Long departmentId,
      String phone,
      Boolean active) {
  }

  private static final Set<String> VALID_ROLES = Set.of("admin", "manager", "user");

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

  public List<UserView> list(String keyword, String role) {
    return users.list(keyword, role);
  }

  @Transactional
  public UserView create(UserInput input, AuthUser operator, String ip) {
    String username = Texts.clean(input.username(), 64);
    if (username == null || !username.matches("^[a-zA-Z0-9_.-]{3,32}$")) {
      throw ApiException.badRequest("用户名需为 3~32 位字母、数字、下划线或点");
    }
    if (users.existsByUsername(username)) {
      throw ApiException.conflict("用户名「" + username + "」已存在");
    }
    String displayName = Texts.clean(input.displayName(), 64);
    if (displayName == null) {
      throw ApiException.badRequest("请填写姓名");
    }
    String password = input.password() == null ? "" : input.password();
    if (password.length() < 6) {
      throw ApiException.badRequest("初始口令至少 6 位");
    }
    String role = normalizeRole(input.role());
    boolean active = input.active() == null || input.active();
    String phone = Texts.clean(input.phone(), 32);

    long id = users.insert(username, displayName, passwords.encode(password), role, input.departmentId(),
        phone, active, clock.now());
    UserView created = users.findViewById(id);
    audit.log("system", operator, "user.create", "user", id,
        "新增用户「" + username + "」（" + displayName + "，" + Texts.ROLE_LABEL.get(role) + "）",
        AuditService.snapshot("username", username, "display_name", displayName, "role", role, "active", active), ip);
    return created;
  }

  @Transactional
  public UserView update(long id, UserInput input, AuthUser operator, String ip) {
    UserView existing = users.findViewById(id);
    if (existing == null) {
      throw ApiException.notFound("用户不存在");
    }
    String displayName = Texts.clean(input.displayName(), 64);
    if (displayName == null) {
      throw ApiException.badRequest("请填写姓名");
    }
    String role = input.role() == null || input.role().isBlank() ? existing.role() : normalizeRole(input.role());
    boolean active = input.active() == null ? existing.active() : input.active();
    String phone = Texts.clean(input.phone(), 32);

    if (id == operator.id()) {
      if (!active) {
        throw ApiException.conflict("不能停用当前登录的账号");
      }
      if (!"admin".equals(role)) {
        throw ApiException.conflict("不能降低当前登录管理员的权限");
      }
    }
    if ("admin".equals(existing.role()) && existing.active() && (!"admin".equals(role) || !active)) {
      if (users.countActiveAdmins() <= 1) {
        throw ApiException.conflict("系统需至少保留一个启用状态的管理员");
      }
    }

    users.update(id, displayName, role, input.departmentId(), phone, active, clock.now());
    boolean passwordReset = false;
    if (input.password() != null && !input.password().isEmpty()) {
      if (input.password().length() < 6) {
        throw ApiException.badRequest("新口令至少 6 位");
      }
      users.updatePassword(id, passwords.encode(input.password()), clock.now());
      passwordReset = true;
    }

    List<String> changes = new ArrayList<>();
    AuditService.addChange(changes, "姓名", existing.displayName(), displayName);
    AuditService.addChange(changes, "角色", Texts.ROLE_LABEL.getOrDefault(existing.role(), existing.role()),
        Texts.ROLE_LABEL.getOrDefault(role, role));
    AuditService.addChange(changes, "状态", existing.active() ? "启用" : "停用", active ? "启用" : "停用");
    AuditService.addChange(changes, "手机", existing.phone(), phone);
    if (passwordReset) {
      changes.add("已重置口令");
    }

    UserView updated = users.findViewById(id);
    audit.log("system", operator, "user.update", "user", id,
        "修改用户「" + existing.username() + "」" + (changes.isEmpty() ? "" : "：" + AuditService.join(changes)),
        AuditService.snapshot("password_reset", passwordReset, "role", role, "active", active), ip);
    return updated;
  }

  @Transactional
  public void resetPassword(long id, String newPassword, AuthUser operator, String ip) {
    UserView existing = users.findViewById(id);
    if (existing == null) {
      throw ApiException.notFound("用户不存在");
    }
    if (newPassword == null || newPassword.length() < 6) {
      throw ApiException.badRequest("新口令至少 6 位");
    }
    users.updatePassword(id, passwords.encode(newPassword), clock.now());
    audit.log("system", operator, "user.reset_password", "user", id,
        "重置用户「" + existing.username() + "」的登录口令", null, ip);
  }

  @Transactional
  public void delete(long id, AuthUser operator, String ip) {
    UserView existing = users.findViewById(id);
    if (existing == null) {
      throw ApiException.notFound("用户不存在");
    }
    if (id == operator.id()) {
      throw ApiException.conflict("不能删除当前登录账号");
    }
    if ("admin".equals(existing.role()) && existing.active() && users.countActiveAdmins() <= 1) {
      throw ApiException.conflict("系统需至少保留一个启用状态的管理员");
    }
    try {
      users.delete(id);
    } catch (DataAccessException error) {
      if (SqlErrors.isForeignKeyViolation(error)) {
        throw ApiException.conflict("该用户有关联的台账、借还或维修记录，无法删除，请改为停用");
      }
      throw error;
    }
    audit.log("system", operator, "user.delete", "user", id,
        "删除用户「" + existing.username() + "」（" + existing.displayName() + "）", null, ip);
  }

  private String normalizeRole(String role) {
    String value = role == null || role.isBlank() ? "user" : role.trim().toLowerCase();
    if (!VALID_ROLES.contains(value)) {
      throw ApiException.badRequest("角色不合法（可选：admin / manager / user）");
    }
    return value;
  }
}
