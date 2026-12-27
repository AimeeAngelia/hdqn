package cn.edu.henu.hdqn.system.settings;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.ClientIp;
import cn.edu.henu.hdqn.security.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/setup")
public class SetupController {

  private final PlatformSettingsService settings;
  private final SessionService sessions;

  public SetupController(PlatformSettingsService settings, SessionService sessions) {
    this.settings = settings;
    this.sessions = sessions;
  }

  @GetMapping("/status")
  public ApiResponse<PlatformSettingsService.SetupStatusView> status() {
    return ApiResponse.ok(settings.getPublicStatus());
  }

  @PostMapping("/complete")
  public ApiResponse<AuthUser.PublicView> complete(
      @Valid @RequestBody PlatformSettingsService.SetupCompleteInput input,
      HttpServletRequest request,
      HttpServletResponse response) {
    AuthUser admin = settings.completeSetup(input, ClientIp.of(request));
    String token = sessions.createToken(admin.id());
    response.addHeader(HttpHeaders.SET_COOKIE, sessions.sessionCookie(token, request).toString());
    return ApiResponse.ok(admin.toPublic());
  }
}
