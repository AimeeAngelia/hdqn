package cn.edu.henu.youth.equipment.device;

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
@RequestMapping("/api/v1/equipment/devices")
public class DeviceController {

  public record ImportInput(List<DeviceService.ImportItem> items) {
  }

  private final DeviceService devices;

  public DeviceController(DeviceService devices) {
    this.devices = devices;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> list(
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false, name = "category_id") Long categoryId,
      @RequestParam(required = false, name = "location_id") Long locationId,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20", name = "page_size") int pageSize) {
    return ApiResponse.ok(devices.list(keyword, categoryId, locationId, status, page, pageSize));
  }

  @GetMapping("/options")
  public ApiResponse<List<Map<String, Object>>> options(
      @RequestParam(required = false, name = "exclude_status") String excludeStatus,
      @RequestParam(defaultValue = "true", name = "only_available") boolean onlyAvailable) {
    return ApiResponse.ok(devices.options(excludeStatus, onlyAvailable));
  }

  @GetMapping("/status-counts")
  public ApiResponse<Map<String, Long>> statusCounts() {
    return ApiResponse.ok(devices.statusCounts());
  }

  @GetMapping("/{id}")
  public ApiResponse<Map<String, Object>> detail(@PathVariable long id) {
    return ApiResponse.ok(devices.detail(id));
  }

  @PostMapping
  @RequireRole({"admin", "manager"})
  public ApiResponse<Map<String, Object>> create(
      @RequestBody DeviceService.DeviceInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(devices.create(input, user, ClientIp.of(request)));
  }

  @PutMapping("/{id}")
  @RequireRole({"admin", "manager"})
  public ApiResponse<Map<String, Object>> update(
      @PathVariable long id,
      @RequestBody DeviceService.DeviceInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(devices.update(id, input, user, ClientIp.of(request)));
  }

  @PostMapping("/{id}/retire")
  @RequireRole({"admin", "manager"})
  public ApiResponse<Void> retire(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    devices.retire(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @DeleteMapping("/{id}")
  @RequireRole({"admin", "manager"})
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    devices.delete(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/import")
  @RequireRole({"admin", "manager"})
  public ApiResponse<Map<String, Object>> importItems(
      @RequestBody ImportInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(devices.importItems(input == null ? List.of() : input.items(), user, ClientIp.of(request)));
  }
}
