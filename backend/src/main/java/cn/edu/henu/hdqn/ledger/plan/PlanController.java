package cn.edu.henu.hdqn.ledger.plan;

import cn.edu.henu.hdqn.common.ApiException;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ledger/plans")
@RequireSystem(SystemRegistry.LEDGER)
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
  public ApiResponse<PlanDtos.PlanListView> list(
      @RequestParam(required = false) String month,
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    return ApiResponse.ok(plans.list(month, state, keyword, mine, user));
  }

  @PostMapping
  public ApiResponse<PlanView> create(
      @RequestBody PlanService.PlanInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(plans.create(input, user, ClientIp.of(request)));
  }

  @PutMapping("/{id}")
  public ApiResponse<PlanView> update(
      @PathVariable long id,
      @RequestBody PlanService.PlanInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(plans.update(id, input, user, ClientIp.of(request)));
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
  public ApiResponse<PlanDtos.BulkDeleteResult> bulkDelete(
      @RequestBody BulkDeleteInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    int deleted = plans.bulkDelete(input == null ? List.of() : input.ids(), user, ClientIp.of(request));
    return ApiResponse.ok(new PlanDtos.BulkDeleteResult(deleted));
  }

  @PostMapping("/{id}/link")
  public ApiResponse<PlanView> link(
      @PathVariable long id,
      @RequestBody LinkInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    if (input == null || input.articleId() == null) {
      throw ApiException.badRequest("请选择要关联的推文");
    }
    return ApiResponse.ok(plans.link(id, input.articleId(), user, ClientIp.of(request)));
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
  public ApiResponse<PlanDtos.ImportResult> importRows(
      @RequestBody ImportInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(plans.importRows(input == null ? List.of() : input.rows(), user, ClientIp.of(request)));
  }
}
