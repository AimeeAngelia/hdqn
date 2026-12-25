package cn.edu.henu.youth.config;

import cn.edu.henu.youth.security.AuthInterceptor;
import cn.edu.henu.youth.security.RoleInterceptor;
import java.util.Arrays;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

  private final AuthInterceptor authInterceptor;
  private final RoleInterceptor roleInterceptor;
  private final AppProperties properties;

  public WebConfig(AuthInterceptor authInterceptor, RoleInterceptor roleInterceptor, AppProperties properties) {
    this.authInterceptor = authInterceptor;
    this.roleInterceptor = roleInterceptor;
    this.properties = properties;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(authInterceptor)
        .addPathPatterns("/api/v1/**")
        .excludePathPatterns(
            "/api/v1/health",
            "/api/v1/auth/login",
            "/api/v1/auth/logout");

    registry.addInterceptor(roleInterceptor)
        .addPathPatterns("/api/v1/**")
        .excludePathPatterns(
            "/api/v1/health",
            "/api/v1/auth/login",
            "/api/v1/auth/logout");
  }

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    String origins = properties.getCorsAllowOrigin();
    if (origins == null || origins.isBlank()) {
      return;
    }
    String[] allowed = Arrays.stream(origins.split(","))
        .map(String::trim)
        .filter(s -> !s.isEmpty())
        .toArray(String[]::new);
    if (allowed.length > 0) {
      registry.addMapping("/api/**")
          .allowedOrigins(allowed)
          .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
          .allowedHeaders("*")
          .allowCredentials(true);
    }
  }
}
