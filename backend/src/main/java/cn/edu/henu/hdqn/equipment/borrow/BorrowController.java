package cn.edu.henu.hdqn.equipment.borrow;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.common.PageResponse;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.ClientIp;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/equipment/borrows")
@RequireSystem(SystemRegistry.EQUIPMENT)
public class BorrowController {

  private final BorrowService borrows;

  public BorrowController(BorrowService borrows) {
    this.borrows = borrows;
  }

  @GetMapping
  public ApiResponse<PageResponse<BorrowDtos.BorrowView>> list(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "false") boolean overdue,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {
    return ApiResponse.ok(borrows.list(user, keyword, status, overdue, page, pageSize));
  }

  @GetMapping("/mine")
  public ApiResponse<PageResponse<BorrowDtos.BorrowView>> mine(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      @RequestParam(required = false) String keyword,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {
    return ApiResponse.ok(borrows.mine(user, keyword, status, page, pageSize));
  }

  @GetMapping("/overdue")
  public ApiResponse<PageResponse<BorrowDtos.BorrowView>> overdue(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "20") int pageSize) {
    return ApiResponse.ok(borrows.overdue(user, keyword, page, pageSize));
  }

  @PostMapping
  public ApiResponse<BorrowDtos.BorrowCreateResult> create(
      @RequestBody BorrowService.BorrowCreateInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(borrows.create(input, user, ClientIp.of(request)));
  }

  @PostMapping("/{id}/approve")
  @RequireSystem(value = SystemRegistry.EQUIPMENT, roles = {"admin", "manager"})
  public ApiResponse<Void> approve(
      @PathVariable long id,
      @RequestBody(required = false) BorrowService.ApproveInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    borrows.approve(id, input, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/{id}/reject")
  @RequireSystem(value = SystemRegistry.EQUIPMENT, roles = {"admin", "manager"})
  public ApiResponse<Void> reject(
      @PathVariable long id,
      @RequestBody(required = false) BorrowService.RejectInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    borrows.reject(id, input, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/{id}/return")
  public ApiResponse<BorrowDtos.BorrowReturnResult> returnDevice(
      @PathVariable long id,
      @RequestBody BorrowService.ReturnInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(borrows.returnDevice(id, input, user, ClientIp.of(request)));
  }

  @PostMapping("/{id}/cancel")
  public ApiResponse<Void> cancel(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    borrows.cancel(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }
}
