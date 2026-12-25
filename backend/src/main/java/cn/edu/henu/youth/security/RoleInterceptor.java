package cn.edu.henu.youth.security;

import cn.edu.henu.youth.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class RoleInterceptor implements HandlerInterceptor {

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    if (!(handler instanceof HandlerMethod method)) {
      return true;
    }
    RequireRole annotation = method.getMethodAnnotation(RequireRole.class);
    if (annotation == null) {
      annotation = method.getBeanType().getAnnotation(RequireRole.class);
    }
    if (annotation == null) {
      return true;
    }
    AuthUser user = (AuthUser) request.getAttribute(AuthInterceptor.CURRENT_USER);
    if (user == null) {
      throw ApiException.unauthorized("请先登录");
    }
    boolean allowed = Arrays.asList(annotation.value()).contains(user.role());
    if (!allowed) {
      throw ApiException.forbidden("当前角色无权执行该操作");
    }
    return true;
  }
}
