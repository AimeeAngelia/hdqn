package cn.edu.henu.hdqn.equipment.repair;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.common.PageResponse;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.ClientIp;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/equipment/repairs")
@RequireSystem(SystemRegistry.EQUIPMENT)
public class RepairController {

  private final RepairService repairs;

  public RepairController(RepairService repairs) {
    this.repairs = repairs;
  }

  @GetMapping
  public ApiResponse<PageResponse<RepairDtos.RepairView>> list(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {
    return ApiResponse.ok(repairs.list(user, status, keyword, mine, page, pageSize));
  }

  @PostMapping
  public ApiResponse<RepairDtos.RepairCreateResult> create(
      @RequestBody RepairService.RepairCreateInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(repairs.create(input, user, ClientIp.of(request)));
  }

  @PostMapping("/{id}/resolve")
  @RequireSystem(value = SystemRegistry.EQUIPMENT, roles = {"admin", "manager"})
  public ApiResponse<Void> resolve(
      @PathVariable long id,
      @RequestBody(required = false) RepairService.RepairResolveInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    repairs.resolve(id, input, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @DeleteMapping("/{id}")
  @RequireSystem(value = SystemRegistry.EQUIPMENT, roles = {"admin"})
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    repairs.delete(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }
}
