package cn.edu.henu.hdqn.weekly.activity;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.common.PageResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/weekly/activities")
@RequireSystem(SystemRegistry.WEEKLY)
public class WeeklyActivityController {

  private final WeeklyActivityService service;

  public WeeklyActivityController(WeeklyActivityService service) {
    this.service = service;
  }

  @GetMapping
  public ApiResponse<PageResponse<WeeklyActivityDtos.ActivityView>> list(
      @RequestParam(required = false) Long issueId,
      @RequestParam(required = false) String level,
      @RequestParam(required = false) Long unitId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String campus,
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "50") int pageSize,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    return ApiResponse.ok(service.list(issueId, level, unitId, status, campus, keyword, mine, page, pageSize, user));
  }

  @GetMapping("/{id}")
  public ApiResponse<WeeklyActivityDtos.ActivityView> detail(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    return ApiResponse.ok(service.getById(id, user));
  }

  @PostMapping
  public ApiResponse<WeeklyActivityDtos.ActivityView> create(
      @RequestBody WeeklyActivityDtos.ActivityInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(service.create(input, user, ClientIp.of(request)));
  }

  @PutMapping("/{id}")
  public ApiResponse<WeeklyActivityDtos.ActivityView> update(
      @PathVariable long id,
      @RequestBody WeeklyActivityDtos.ActivityInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(service.update(id, input, user, ClientIp.of(request)));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    service.delete(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/{id}/review")
  @RequireSystem(value = SystemRegistry.WEEKLY, roles = {SystemRegistry.ROLE_ADMIN, SystemRegistry.ROLE_EDITOR})
  public ApiResponse<WeeklyActivityDtos.ActivityView> review(
      @PathVariable long id,
      @RequestBody WeeklyActivityDtos.ReviewInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(service.review(id, input, user, ClientIp.of(request)));
  }

  @PostMapping("/reorder")
  @RequireSystem(value = SystemRegistry.WEEKLY, roles = {SystemRegistry.ROLE_ADMIN, SystemRegistry.ROLE_EDITOR})
  public ApiResponse<Void> reorder(
      @RequestBody WeeklyActivityDtos.ReorderInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    service.reorder(input, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/export-query")
  public ApiResponse<List<WeeklyActivityDtos.ActivityView>> exportQuery(
      @RequestBody(required = false) WeeklyActivityDtos.ExportQueryInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    return ApiResponse.ok(service.queryForExport(input, user));
  }

  @PostMapping("/import")
  @RequireSystem(value = SystemRegistry.WEEKLY, roles = {SystemRegistry.ROLE_ADMIN, SystemRegistry.ROLE_EDITOR})
  public ApiResponse<WeeklyActivityDtos.BatchImportResult> batchImport(
      @RequestBody WeeklyActivityDtos.BatchImportInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(service.batchImport(input, user, ClientIp.of(request)));
  }
}
