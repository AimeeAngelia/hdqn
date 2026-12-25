package cn.edu.henu.youth.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import org.bouncycastle.crypto.generators.SCrypt;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 统一口令服务：
 * - 新账号与重设口令统一使用 BCrypt；
 * - 兼容旧版 Node 版工作台账留下的 scrypt$salt$hex 格式，登录成功后自动无感升级为 BCrypt。
 */
@Component
public class PasswordService {

  private static final int SCRYPT_N = 16384;
  private static final int SCRYPT_R = 8;
  private static final int SCRYPT_P = 1;
  private static final int SCRYPT_LEN = 32;

  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

  public String encode(String raw) {
    return encoder.encode(raw);
  }

  public boolean matches(String raw, String stored) {
    if (raw == null || stored == null) {
      return false;
    }
    if (stored.startsWith("scrypt$")) {
      return matchesScrypt(raw, stored);
    }
    if (stored.startsWith("$2")) {
      return encoder.matches(raw, stored);
    }
    return false;
  }

  public boolean needsUpgrade(String stored) {
    return stored != null && stored.startsWith("scrypt$");
  }

  private boolean matchesScrypt(String raw, String stored) {
    String[] parts = stored.split("\\$");
    if (parts.length != 3 || parts[1].isEmpty() || parts[2].isEmpty()) {
      return false;
    }
    byte[] salt = parts[1].getBytes(StandardCharsets.UTF_8);
    byte[] expected;
    try {
      expected = HexFormat.of().parseHex(parts[2]);
    } catch (IllegalArgumentException error) {
      return false;
    }
    byte[] calculated = SCrypt.generate(raw.getBytes(StandardCharsets.UTF_8), salt, SCRYPT_N, SCRYPT_R, SCRYPT_P,
        SCRYPT_LEN);
    return MessageDigest.isEqual(calculated, expected);
  }
}
