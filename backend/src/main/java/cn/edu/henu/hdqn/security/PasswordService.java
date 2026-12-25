package cn.edu.henu.hdqn.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 标准 BCrypt 口令哈希与校验服务。
 */
@Component
public class PasswordService {

  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

  public String encode(String raw) {
    return encoder.encode(raw);
  }

  public boolean matches(String raw, String stored) {
    if (raw == null || stored == null || !stored.startsWith("$2")) {
      return false;
    }
    return encoder.matches(raw, stored);
  }
}
