package cn.edu.henu.hdqn.security;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.system.audit.AuditService;
import cn.edu.henu.hdqn.system.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  public record LoginInput(
      @NotBlank(message = "请输入用户名") String username,
      @NotBlank(message = "请输入口令") String password) {
  }

  public record ChangePasswordInput(
      @NotBlank(message = "请输入原口令") String oldPassword,
      @NotBlank(message = "请输入新口令") @Size(min = 6, message = "新口令至少 6 位") String newPassword) {
  }

  private final UserRepository users;
  private final PasswordService passwords;
  private final SessionService sessions;
  private final LoginRateLimiter limiter;
  private final AuditService audit;
  private final ClockService clock;

  public AuthController(UserRepository users, PasswordService passwords, SessionService sessions,
      LoginRateLimiter limiter, AuditService audit, ClockService clock) {
    this.users = users;
    this.passwords = passwords;
    this.sessions = sessions;
    this.limiter = limiter;
    this.audit = audit;
    this.clock = clock;
  }

  @PostMapping("/login")
  public ApiResponse<AuthUser.PublicView> login(@Valid @RequestBody LoginInput input,
      HttpServletRequest request, HttpServletResponse response) {
    String ip = ClientIp.of(request);
    if (limiter.isBlocked(ip)) {
      throw ApiException.tooMany("登录尝试次数过多，请稍后再试");
    }
    String username = input.username().trim();
    Optional<AuthUser> found = users.findAuthByUsername(username);
    boolean valid = found.isPresent() && found.get().active()
        && passwords.matches(input.password(), found.get().passwordHash());

    if (!valid) {
      limiter.recordFailure(ip);
      audit.log(SystemRegistry.ADMIN, "auth", null, "auth.login_failed", "auth", null,
          "登录失败：" + username + (found.isPresent() && !found.get().active() ? "（账号已停用）" : ""), null, ip);
      throw ApiException.unauthorized("用户名或口令不正确，或账号已停用");
    }

    AuthUser user = found.get();
    if (!user.superAdmin() && user.systemRoles().isEmpty()) {
      audit.log(SystemRegistry.ADMIN, "auth", user, "auth.login_denied", "auth", user.id(),
          "登录被拒：账号未分配任何子系统权限", null, ip);
      throw ApiException.forbidden("该账号尚未分配任何子系统权限，请联系管理员");
    }

    limiter.reset(ip);
    String token = sessions.createToken(user.id());
    response.addHeader(HttpHeaders.SET_COOKIE, sessions.sessionCookie(token, request).toString());

    audit.log(user.primarySystemCode(), "auth", user, "auth.login", "auth", user.id(), "登录平台", null, ip);
    return ApiResponse.ok(user.toPublic());
  }

  @PostMapping("/logout")
  public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
    sessions.tokenFrom(request)
        .flatMap(sessions::readToken)
        .flatMap(users::findAuthById)
        .ifPresent(user -> audit.log(user.primarySystemCode(), "auth", user, "auth.logout", "auth",
            user.id(), "退出登录", null, ClientIp.of(request)));
    response.addHeader(HttpHeaders.SET_COOKIE, sessions.clearCookie(request).toString());
    return ApiResponse.ok();
  }

  @GetMapping("/me")
  public ApiResponse<AuthUser.PublicView> me(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    return ApiResponse.ok(user.toPublic());
  }

  @PutMapping("/me/password")
  public ApiResponse<Void> changePassword(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      @Valid @RequestBody ChangePasswordInput input,
      HttpServletRequest request) {
    if (!passwords.matches(input.oldPassword(), user.passwordHash())) {
      throw ApiException.badRequest("原口令不正确");
    }
    if (input.newPassword().equals(input.oldPassword())) {
      throw ApiException.badRequest("新口令不能与原口令相同");
    }
    users.updatePassword(user.id(), passwords.encode(input.newPassword()), clock.now());
    audit.log(user.primarySystemCode(), "auth", user, "auth.change_password", "user",
        user.id(), "修改了个人登录口令", null, ClientIp.of(request));
    return ApiResponse.ok();
  }
}
