package cn.edu.henu.youth.security;

import cn.edu.henu.youth.common.ApiException;
import cn.edu.henu.youth.system.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {

  public static final String CURRENT_USER = "CURRENT_AUTH_USER";

  private final SessionService sessions;
  private final UserRepository users;

  public AuthInterceptor(SessionService sessions, UserRepository users) {
    this.sessions = sessions;
    this.users = users;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
      return true;
    }
    Optional<Long> userId = sessions.tokenFrom(request).flatMap(sessions::readToken);
    if (userId.isEmpty()) {
      throw ApiException.unauthorized("请先登录");
    }
    Optional<AuthUser> user = users.findAuthById(userId.get());
    if (user.isEmpty() || !user.get().active()) {
      throw ApiException.unauthorized("账号不存在或已停用，请重新登录");
    }
    request.setAttribute(CURRENT_USER, user.get());
    return true;
  }
}
