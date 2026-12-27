package cn.edu.henu.hdqn.weekly.issue;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.ClientIp;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/weekly/issues")
@RequireSystem(SystemRegistry.WEEKLY)
public class WeeklyIssueController {

  private final WeeklyIssueService service;

  public WeeklyIssueController(WeeklyIssueService service) {
    this.service = service;
  }

  @GetMapping
  public ApiResponse<List<WeeklyIssueDtos.IssueView>> list() {
    return ApiResponse.ok(service.listAll());
  }

  @GetMapping("/active")
  public ApiResponse<WeeklyIssueDtos.IssueView> active() {
    return ApiResponse.ok(service.findActive());
  }

  @PostMapping
  @RequireSystem(value = SystemRegistry.WEEKLY, roles = {SystemRegistry.ROLE_ADMIN})
  public ApiResponse<WeeklyIssueDtos.IssueView> create(
      @RequestBody WeeklyIssueDtos.IssueInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(service.create(input, user, ClientIp.of(request)));
  }

  @PutMapping("/{id}")
  @RequireSystem(value = SystemRegistry.WEEKLY, roles = {SystemRegistry.ROLE_ADMIN, SystemRegistry.ROLE_EDITOR})
  public ApiResponse<WeeklyIssueDtos.IssueView> update(
      @PathVariable long id,
      @RequestBody WeeklyIssueDtos.IssueInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(service.update(id, input, user, ClientIp.of(request)));
  }

  @PostMapping("/{id}/status")
  @RequireSystem(value = SystemRegistry.WEEKLY, roles = {SystemRegistry.ROLE_ADMIN, SystemRegistry.ROLE_EDITOR})
  public ApiResponse<WeeklyIssueDtos.IssueView> updateStatus(
      @PathVariable long id,
      @RequestBody WeeklyIssueDtos.StatusInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(service.updateStatus(id, input == null ? null : input.status(), user, ClientIp.of(request)));
  }

  @DeleteMapping("/{id}")
  @RequireSystem(value = SystemRegistry.WEEKLY, roles = {SystemRegistry.ROLE_ADMIN})
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    service.delete(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }
}
