package cn.edu.henu.hdqn.system.user;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.ClientIp;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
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
public class UserController {

  public record ResetPasswordInput(String password) {
  }

  private final UserService users;

  public UserController(UserService users) {
    this.users = users;
  }

  @GetMapping
  public ApiResponse<List<UserView>> list(
      @RequestParam(defaultValue = "admin") String scope,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String role,
      @RequestParam(required = false) Long departmentId,
      @RequestParam(required = false) Boolean active,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator) {
    return ApiResponse.ok(users.list(scope, keyword, role, departmentId, active, operator));
  }

  @PostMapping
  public ApiResponse<UserView> create(
      @RequestParam(defaultValue = "admin") String scope,
      @RequestBody UserService.UserInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator,
      HttpServletRequest request) {
    return ApiResponse.ok(users.create(scope, input, operator, ClientIp.of(request)));
  }

  @PostMapping("/bind")
  public ApiResponse<UserView> bind(
      @RequestParam String scope,
      @RequestBody UserService.BindInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator,
      HttpServletRequest request) {
    return ApiResponse.ok(users.bind(scope, input, operator, ClientIp.of(request)));
  }

  @DeleteMapping("/{id}/bind")
  public ApiResponse<Void> unbind(
      @PathVariable long id,
      @RequestParam String scope,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator,
      HttpServletRequest request) {
    users.unbind(scope, id, operator, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PutMapping("/{id}")
  public ApiResponse<UserView> update(
      @PathVariable long id,
      @RequestParam(defaultValue = "admin") String scope,
      @RequestBody UserService.UserInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator,
      HttpServletRequest request) {
    return ApiResponse.ok(users.update(scope, id, input, operator, ClientIp.of(request)));
  }

  @PostMapping("/{id}/reset-password")
  public ApiResponse<Void> resetPassword(
      @PathVariable long id,
      @RequestParam(defaultValue = "admin") String scope,
      @RequestBody(required = false) ResetPasswordInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator,
      HttpServletRequest request) {
    users.resetPassword(scope, id, input == null ? null : input.password(), operator, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestParam(defaultValue = "admin") String scope,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser operator,
      HttpServletRequest request) {
    users.delete(scope, id, operator, ClientIp.of(request));
    return ApiResponse.ok();
  }
}
