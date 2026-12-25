package cn.edu.henu.youth.security;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.common.ApiResponse;
import cn.edu.henu.youth.common.ClockService;
import cn.edu.henu.youth.system.audit.AuditService;
import cn.edu.henu.youth.system.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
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

  public record LoginInput(String username, String password) {
  }

  public record ChangePasswordInput(String oldPassword, String newPassword) {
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
  public ApiResponse<Map<String, Object>> login(@RequestBody(required = false) LoginInput input,
      HttpServletRequest request, HttpServletResponse response) {
    String ip = ClientIp.of(request);
    if (limiter.isBlocked(ip)) {
      throw ApiException.tooMany("登录尝试次数过多，请稍后再试");
    }
    String username = input == null || input.username() == null ? "" : input.username().trim();
    String password = input == null || input.password() == null ? "" : input.password();
    if (username.isEmpty() || password.isEmpty()) {
      throw ApiException.badRequest("请输入用户名和口令");
    }

    Optional<AuthUser> found = users.findAuthByUsername(username);
    boolean valid = found.isPresent() && found.get().active()
        && passwords.matches(password, found.get().passwordHash());

    if (!valid) {
      limiter.recordFailure(ip);
      audit.log("auth", null, "auth.login_failed", "auth", null,
          "登录失败：" + username + (found.isPresent() && !found.get().active() ? "（账号已停用）" : ""), null, ip);
      throw ApiException.unauthorized("用户名或口令不正确，或账号已停用");
    }

    AuthUser user = found.get();
    limiter.reset(ip);

    // 兼容旧版 Node 版留下的 scrypt 哈希，登录成功后无感升级为 BCrypt
    if (passwords.needsUpgrade(user.passwordHash())) {
      users.updatePassword(user.id(), passwords.encode(password), clock.now());
    }

    String token = sessions.createToken(user.id());
    response.addHeader(HttpHeaders.SET_COOKIE, sessions.sessionCookie(token, request).toString());

    audit.log("auth", user, "auth.login", "auth", user.id(), "登录平台", null, ip);
    return ApiResponse.ok(Map.of("user", user.toPublic()));
  }

  @PostMapping("/logout")
  public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
    sessions.tokenFrom(request)
        .flatMap(sessions::readToken)
        .flatMap(users::findAuthById)
        .ifPresent(user -> audit.log("auth", user, "auth.logout", "auth", user.id(), "退出登录", null, ClientIp.of(request)));
    response.addHeader(HttpHeaders.SET_COOKIE, sessions.clearCookie(request).toString());
    return ApiResponse.ok();
  }

  @GetMapping("/me")
  public ApiResponse<Map<String, Object>> me(@RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    return ApiResponse.ok(Map.of("user", user.toPublic()));
  }

  @PutMapping("/me/password")
  public ApiResponse<Void> changePassword(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      @RequestBody(required = false) ChangePasswordInput input,
      HttpServletRequest request) {
    String oldPassword = input == null || input.oldPassword() == null ? "" : input.oldPassword();
    String newPassword = input == null || input.newPassword() == null ? "" : input.newPassword();

    if (!passwords.matches(oldPassword, user.passwordHash())) {
      throw ApiException.badRequest("原口令不正确");
    }
    if (newPassword.length() < 6) {
      throw ApiException.badRequest("新口令至少 6 位");
    }
    if (newPassword.equals(oldPassword)) {
      throw ApiException.badRequest("新口令不能与原口令相同");
    }

    users.updatePassword(user.id(), passwords.encode(newPassword), clock.now());
    audit.log("auth", user, "auth.change_password", "user", user.id(), "修改了个人登录口令", null, ClientIp.of(request));
    return ApiResponse.ok();
  }
}
