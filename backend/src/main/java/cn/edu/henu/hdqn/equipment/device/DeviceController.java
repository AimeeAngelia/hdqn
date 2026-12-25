package cn.edu.henu.hdqn.equipment.device;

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
@RequestMapping("/api/v1/equipment/devices")
@RequireSystem(SystemRegistry.EQUIPMENT)
public class DeviceController {

  public record ImportInput(List<DeviceService.ImportItem> items) {
  }

  private final DeviceService devices;

  public DeviceController(DeviceService devices) {
    this.devices = devices;
  }

  @GetMapping
  public ApiResponse<PageResponse<DeviceDtos.DeviceView>> list(
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) Long categoryId,
      @RequestParam(required = false) Long locationId,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {
    return ApiResponse.ok(devices.list(keyword, categoryId, locationId, status, page, pageSize));
  }

  @GetMapping("/options")
  public ApiResponse<List<DeviceDtos.DeviceOptionView>> options(
      @RequestParam(required = false) String excludeStatus,
      @RequestParam(defaultValue = "true") boolean onlyAvailable) {
    return ApiResponse.ok(devices.options(excludeStatus, onlyAvailable));
  }

  @GetMapping("/status-counts")
  public ApiResponse<DeviceDtos.DeviceStatusCounts> statusCounts() {
    return ApiResponse.ok(devices.statusCounts());
  }

  @GetMapping("/{id}")
  public ApiResponse<DeviceDtos.DeviceDetailView> detail(@PathVariable long id) {
    return ApiResponse.ok(devices.detail(id));
  }

  @PostMapping
  @RequireSystem(value = SystemRegistry.EQUIPMENT, roles = {"admin", "manager"})
  public ApiResponse<DeviceDtos.DeviceView> create(
      @RequestBody DeviceService.DeviceInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(devices.create(input, user, ClientIp.of(request)));
  }

  @PutMapping("/{id}")
  @RequireSystem(value = SystemRegistry.EQUIPMENT, roles = {"admin", "manager"})
  public ApiResponse<DeviceDtos.DeviceView> update(
      @PathVariable long id,
      @RequestBody DeviceService.DeviceInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(devices.update(id, input, user, ClientIp.of(request)));
  }

  @PostMapping("/{id}/retire")
  @RequireSystem(value = SystemRegistry.EQUIPMENT, roles = {"admin", "manager"})
  public ApiResponse<Void> retire(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    devices.retire(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @DeleteMapping("/{id}")
  @RequireSystem(value = SystemRegistry.EQUIPMENT, roles = {"admin", "manager"})
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    devices.delete(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/import")
  @RequireSystem(value = SystemRegistry.EQUIPMENT, roles = {"admin", "manager"})
  public ApiResponse<DeviceDtos.ImportResult> importItems(
      @RequestBody ImportInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(devices.importItems(input == null ? List.of() : input.items(), user, ClientIp.of(request)));
  }
}
