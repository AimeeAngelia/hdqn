package cn.edu.henu.youth.equipment.repair;

import cn.edu.henu.youth.common.ApiResponse;
import cn.edu.henu.youth.security.AuthInterceptor;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.security.ClientIp;
import cn.edu.henu.youth.security.RequireRole;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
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
public class RepairController {

  private final RepairService repairs;

  public RepairController(RepairService repairs) {
    this.repairs = repairs;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> list(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20", name = "page_size") int pageSize) {
    return ApiResponse.ok(repairs.list(user, status, keyword, mine, page, pageSize));
  }

  @PostMapping
  public ApiResponse<Map<String, Object>> create(
      @RequestBody RepairService.RepairCreateInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(repairs.create(input, user, ClientIp.of(request)));
  }

  @PostMapping("/{id}/resolve")
  @RequireRole({"admin", "manager"})
  public ApiResponse<Void> resolve(
      @PathVariable long id,
      @RequestBody(required = false) RepairService.RepairResolveInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    repairs.resolve(id, input, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @DeleteMapping("/{id}")
  @RequireRole({"admin"})
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    repairs.delete(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }
}
