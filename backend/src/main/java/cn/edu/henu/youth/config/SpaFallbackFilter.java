package cn.edu.henu.youth.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 裸机单 Jar 部署时的静态路由与 SPA 回退：
 * - /api/** 直接放行
 * - /portal、/portal/ 重定向至 /app/
 * - /app/** 下无后缀路径转发至 /app/index.html（支持 React Router History 模式刷新）
 */
@Component
public class SpaFallbackFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String path = request.getRequestURI();
    String method = request.getMethod();

    if ("GET".equalsIgnoreCase(method)) {
      if ("/portal".equals(path) || "/portal/".equals(path)) {
        response.setStatus(HttpServletResponse.SC_MOVED_PERMANENTLY);
        response.setHeader("Location", "/app/");
        return;
      }
      if ("/app".equals(path)) {
        response.setStatus(HttpServletResponse.SC_MOVED_PERMANENTLY);
        response.setHeader("Location", "/app/");
        return;
      }
      if (path.startsWith("/app/") && !isStaticAsset(path)) {
        request.getRequestDispatcher("/app/index.html").forward(request, response);
        return;
      }
    }

    filterChain.doFilter(request, response);
  }

  private boolean isStaticAsset(String path) {
    if (path.startsWith("/app/assets/")) {
      return true;
    }
    int lastSlash = path.lastIndexOf('/');
    String lastSegment = lastSlash >= 0 ? path.substring(lastSlash + 1) : path;
    return lastSegment.contains(".");
  }
}
