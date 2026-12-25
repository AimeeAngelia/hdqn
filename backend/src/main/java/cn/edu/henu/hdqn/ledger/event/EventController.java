package cn.edu.henu.hdqn.ledger.event;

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
@RequestMapping("/api/v1/ledger/events")
@RequireSystem(SystemRegistry.LEDGER)
public class EventController {

  public record ImportInput(List<EventService.ImportRow> rows) {
  }

  private final EventService events;

  public EventController(EventService events) {
    this.events = events;
  }

  @GetMapping
  public ApiResponse<List<EventView>> list(
      @RequestParam(required = false) String keyword,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    return ApiResponse.ok(events.list(keyword, mine, user));
  }

  @PostMapping
  public ApiResponse<EventView> create(
      @RequestBody EventInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(events.create(input, user, ClientIp.of(request)));
  }

  @PutMapping("/{id}")
  public ApiResponse<EventView> update(
      @PathVariable long id,
      @RequestBody EventInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(events.update(id, input, user, ClientIp.of(request)));
  }

  @DeleteMapping("/{id}")
  public ApiResponse<Void> delete(
      @PathVariable long id,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    events.delete(id, user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/import")
  public ApiResponse<EventService.ImportResult> importRows(
      @RequestBody ImportInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(events.importRows(input == null ? List.of() : input.rows(), user, ClientIp.of(request)));
  }
}
