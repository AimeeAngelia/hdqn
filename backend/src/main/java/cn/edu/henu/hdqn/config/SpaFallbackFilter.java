package cn.edu.henu.hdqn.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 裸机单 Jar 部署时的 SPA 路由回退：
 * - /app 重定向至 /app/
 * - /app/** 下无后缀路径转发至 /app/index.html
 */
@Component
public class SpaFallbackFilter extends OncePerRequestFilter {

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    if ("GET".equalsIgnoreCase(request.getMethod())) {
      String path = request.getRequestURI();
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
    if (path.startsWith("/app/assets/") || path.startsWith("/assets/") || path.startsWith("/fonts/")) {
      return true;
    }
    int lastSlash = path.lastIndexOf('/');
    String lastSegment = lastSlash >= 0 ? path.substring(lastSlash + 1) : path;
    return lastSegment.contains(".");
  }
}
