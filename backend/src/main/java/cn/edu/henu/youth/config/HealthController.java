package cn.edu.henu.youth.config;

import cn.edu.henu.youth.common.ApiResponse;
import cn.edu.henu.youth.common.ClockService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

  private final ClockService clock;

  public HealthController(ClockService clock) {
    this.clock = clock;
  }

  @GetMapping
  public ApiResponse<Map<String, Object>> health() {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("status", "UP");
    data.put("service", "henu-youth-platform");
    data.put("today", clock.todayText());
    return ApiResponse.ok(data);
  }
}
