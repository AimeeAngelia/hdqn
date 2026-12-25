package cn.edu.henu.hdqn.security;

import cn.edu.henu.hdqn.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
    RequireSystem annotation = method.getMethodAnnotation(RequireSystem.class);
    if (annotation == null) {
      annotation = method.getBeanType().getAnnotation(RequireSystem.class);
    }
    if (annotation == null) {
      return true;
    }
    AuthUser user = (AuthUser) request.getAttribute(AuthInterceptor.CURRENT_USER);
    if (user == null) {
      throw ApiException.unauthorized("请先登录");
    }

    String systemCode = annotation.value();
    if (SystemRegistry.ADMIN.equals(systemCode)) {
      if (!user.superAdmin()) {
        throw ApiException.forbidden("仅总系统管理员可访问该资源");
      }
      return true;
    }

    if (!user.hasSystemAccess(systemCode)) {
      throw ApiException.forbidden("当前账号无权访问「" + SystemRegistry.systemLabel(systemCode) + "」");
    }

    String[] roles = annotation.roles();
    if (roles.length > 0 && !user.hasAnyRoleIn(systemCode, roles)) {
      throw ApiException.forbidden("当前角色无权执行该操作");
    }
    return true;
  }
}
