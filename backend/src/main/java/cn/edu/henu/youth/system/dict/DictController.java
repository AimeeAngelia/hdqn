package cn.edu.henu.youth.system.dict;

import cn.edu.henu.youth.common.ApiResponse;
import cn.edu.henu.youth.security.AuthInterceptor;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.security.ClientIp;
import cn.edu.henu.youth.security.RequireRole;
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

/**
 * 基础字典管理（departments / categories / locations）：登录可读，增改删仅管理员。
 */
@RestController
@RequestMapping("/api/v1/system/dicts/{type}")
public class DictController {

  public record DictInput(String name) {
  }

  private final DictService dicts;

  public DictController(DictService dicts) {
    this.dicts = dicts;
  }

  @GetMapping
  public ApiResponse<List<DictRepository.DictItem>> list(@PathVariable String type) {
    return ApiResponse.ok(dicts.list(type));
  }

  @PostMapping
  @RequireRole({"admin"})
  public ApiResponse<DictRepository.DictItem> create(
      @PathVariable String type,
      @RequestBody(required = false) DictInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(dicts.create(type, input == null ? null : input.name(), user, ClientIp.of(request)));
  }

  @PutMapping("/{id}")
  @RequireRole({"admin"})
  public ApiResponse<DictRepository.DictItem> rename(
      @PathVariable String type,
      @PathVariable long id,
      @RequestBody(required = false) DictInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(dicts.rename(type, id, input == null ? null : input.name(), user, ClientIp.of(request)));
  }

  @DeleteMapping("/{id}")
  @RequireRole({"admin"})
  public ApiResponse<Void> delete(
      @PathVariable String type,
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    dicts.delete(type, id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }
}
