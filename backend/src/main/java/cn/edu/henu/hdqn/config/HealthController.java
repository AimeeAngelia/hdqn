package cn.edu.henu.hdqn.config;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.common.ClockService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

  public record HealthView(String status, String service, String today) {
  }

  private final ClockService clock;

  public HealthController(ClockService clock) {
    this.clock = clock;
  }

  @GetMapping
  public ApiResponse<HealthView> health() {
    return ApiResponse.ok(new HealthView("UP", "hdqn-platform", clock.todayText()));
  }
}
