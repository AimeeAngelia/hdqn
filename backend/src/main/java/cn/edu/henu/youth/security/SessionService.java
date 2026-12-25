package cn.edu.henu.youth.security;

import cn.edu.henu.youth.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * 统一会话 Cookie：userId.expiresMillis.base64url(HMAC-SHA256)。
 * 无服务端 Session 状态，重启不掉登录，前后端同源 HttpOnly Cookie 防止 XSS 窃取。
 */
@Component
public class SessionService {

  public static final String COOKIE_NAME = "qm_session";

  private final AppProperties properties;
  private final byte[] key;
  private final long ttlMillis;

  public SessionService(AppProperties properties) {
    this.properties = properties;
    this.key = sha256Hex("henu-youth::" + properties.getSecret()).getBytes(StandardCharsets.UTF_8);
    this.ttlMillis = Duration.ofDays(Math.max(1, properties.getSessionDays())).toMillis();
  }

  public String createToken(long userId) {
    long expires = System.currentTimeMillis() + ttlMillis;
    String payload = userId + "." + expires;
    return payload + "." + sign(payload);
  }

  public Optional<Long> readToken(String token) {
    if (token == null || token.isEmpty()) {
      return Optional.empty();
    }
    String[] parts = token.split("\\.");
    if (parts.length != 3) {
      return Optional.empty();
    }
    String payload = parts[0] + "." + parts[1];
    byte[] expected = sign(payload).getBytes(StandardCharsets.UTF_8);
    byte[] actual = parts[2].getBytes(StandardCharsets.UTF_8);
    if (expected.length != actual.length || !MessageDigest.isEqual(actual, expected)) {
      return Optional.empty();
    }
    try {
      long expires = Long.parseLong(parts[1]);
      if (System.currentTimeMillis() > expires) {
        return Optional.empty();
      }
      return Optional.of(Long.parseLong(parts[0]));
    } catch (NumberFormatException error) {
      return Optional.empty();
    }
  }

  public Optional<String> tokenFrom(HttpServletRequest request) {
    Cookie[] cookies = request.getCookies();
    if (cookies == null) {
      return Optional.empty();
    }
    for (Cookie cookie : cookies) {
      if (COOKIE_NAME.equals(cookie.getName())) {
        return Optional.ofNullable(cookie.getValue());
      }
    }
    return Optional.empty();
  }

  public ResponseCookie sessionCookie(String value, HttpServletRequest request) {
    return ResponseCookie.from(COOKIE_NAME, value)
        .httpOnly(true)
        .path("/")
        .sameSite("Lax")
        .maxAge(Duration.ofMillis(ttlMillis))
        .secure(isSecure(request))
        .build();
  }

  public ResponseCookie clearCookie(HttpServletRequest request) {
    return ResponseCookie.from(COOKIE_NAME, "")
        .httpOnly(true)
        .path("/")
        .sameSite("Lax")
        .maxAge(0)
        .secure(isSecure(request))
        .build();
  }

  private boolean isSecure(HttpServletRequest request) {
    String mode = properties.getCookieSecure() == null ? "auto" : properties.getCookieSecure().trim().toLowerCase();
    return switch (mode) {
      case "always" -> true;
      case "never" -> false;
      default -> request.isSecure() || "https".equalsIgnoreCase(forwardedProto(request));
    };
  }

  private String forwardedProto(HttpServletRequest request) {
    String header = request.getHeader("X-Forwarded-Proto");
    if (header == null || header.isBlank()) {
      return null;
    }
    return header.split(",")[0].trim();
  }

  private String sign(String payload) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key, "HmacSHA256"));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception error) {
      throw new IllegalStateException("会话签名失败", error);
    }
  }

  private static String sha256Hex(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException error) {
      throw new IllegalStateException("JVM 不支持 SHA-256", error);
    }
  }
}
