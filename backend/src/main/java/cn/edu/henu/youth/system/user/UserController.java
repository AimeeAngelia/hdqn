package cn.edu.henu.youth.system.user;

import cn.edu.henu.youth.common.ApiResponse;
import cn.edu.henu.youth.security.AuthInterceptor;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.security.ClientIp;
import cn.edu.henu.youth.security.RequireRole;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system/users")
@RequireRole({"admin"})
public class UserController {

  public record ResetPasswordInput(String password) {
  }

  private final UserService users;

  public UserController(UserService users) {
    this.users = users;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> list(
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String role) {
    List<UserView> items = users.list(keyword, role);
    return ApiResponse.ok(Map.of("items", items));
  }

  @PostMapping
  public ApiResponse<UserView> create(
      @RequestBody UserService.UserInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator,
      HttpServletRequest request) {
    return ApiResponse.ok(users.create(input, operator, ClientIp.of(request)));
  }

  @PutMapping("/{id}")
  public ApiResponse<UserView> update(
      @PathVariable long id,
      @RequestBody UserService.UserInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator,
      HttpServletRequest request) {
    return ApiResponse.ok(users.update(id, input, operator, ClientIp.of(request)));
  }

  @PostMapping("/{id}/reset-password")
  public ApiResponse<Void> resetPassword(
      @PathVariable long id,
      @RequestBody(required = false) ResetPasswordInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator,
      HttpServletRequest request) {
    users.resetPassword(id, input == null ? null : input.password(), operator, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator,
      HttpServletRequest request) {
    users.delete(id, operator, ClientIp.of(request));
    return ApiResponse.ok();
  }
}
