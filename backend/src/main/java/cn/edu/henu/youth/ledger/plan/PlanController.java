package cn.edu.henu.youth.ledger.plan;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.common.ApiResponse;
import cn.edu.henu.youth.security.AuthInterceptor;
import cn.edu.henu.youth.security.AuthUser;
import cn.edu.henu.youth.security.ClientIp;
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
@RequestMapping("/api/v1/ledger/plans")
public class PlanController {

  public record BulkDeleteInput(List<Long> ids) {
  }

  public record LinkInput(Long articleId) {
  }

  public record ImportInput(List<PlanService.ImportRow> rows) {
  }

  private final PlanService plans;

  public PlanController(PlanService plans) {
    this.plans = plans;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> list(
      @RequestParam(required = false) String month,
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    return ApiResponse.ok(plans.list(month, state, keyword, mine, user));
  }

  @PostMapping
  public ApiResponse<Map<String, Object>> create(
      @RequestBody PlanService.PlanInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(Map.of("item", plans.create(input, user, ClientIp.of(request))));
  }

  @PutMapping("/{id}")
  public ApiResponse<Map<String, Object>> update(
      @PathVariable long id,
      @RequestBody PlanService.PlanInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(Map.of("item", plans.update(id, input, user, ClientIp.of(request))));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    plans.delete(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/bulk-delete")
  public ApiResponse<Map<String, Object>> bulkDelete(
      @RequestBody BulkDeleteInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    int deleted = plans.bulkDelete(input == null ? List.of() : input.ids(), user, ClientIp.of(request));
    return ApiResponse.ok(Map.of("deleted", deleted));
  }

  @PostMapping("/{id}/link")
  public ApiResponse<Map<String, Object>> link(
      @PathVariable long id,
      @RequestBody LinkInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    if (input == null || input.articleId() == null) {
      throw ApiException.badRequest("请选择要关联的推文");
    }
    return ApiResponse.ok(Map.of("item", plans.link(id, input.articleId(), user, ClientIp.of(request))));
  }

  @DeleteMapping("/{id}/link")
  public ApiResponse<Void> unlink(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    plans.unlink(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/import")
  public ApiResponse<Map<String, Object>> importRows(
      @RequestBody ImportInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(plans.importRows(input == null ? List.of() : input.rows(), user, ClientIp.of(request)));
  }
}
