package cn.edu.henu.hdqn.config;

import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.RoleInterceptor;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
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
            "/api/v1/auth/logout",
            "/api/v1/setup/status",
            "/api/v1/setup/complete");

    registry.addInterceptor(roleInterceptor)
        .addPathPatterns("/api/v1/**")
        .excludePathPatterns(
            "/api/v1/health",
            "/api/v1/auth/login",
            "/api/v1/auth/logout",
            "/api/v1/setup/status",
            "/api/v1/setup/complete");
  }

  @Override
  public void addResourceHandlers(ResourceHandlerRegistry registry) {
    CacheControl immutable = CacheControl.maxAge(30, TimeUnit.DAYS).cachePublic().immutable();
    registry.addResourceHandler("/assets/**")
        .addResourceLocations("classpath:/static/assets/")
        .setCacheControl(immutable);
    registry.addResourceHandler("/fonts/**")
        .addResourceLocations("classpath:/static/fonts/")
        .setCacheControl(immutable);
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
