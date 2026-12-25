package cn.edu.henu.youth.security;

import cn.edu.henu.youth.config.AppProperties;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 登录失败限流：同一 IP 在滑动窗口内超过阈值则临时拒绝登录。
 */
@Component
public class LoginRateLimiter {

  private final long windowMillis;
  private final int maxFailures;
  private final Map<String, Deque<Long>> attempts = new ConcurrentHashMap<>();

  public LoginRateLimiter(AppProperties properties) {
    this.windowMillis = Duration.ofMinutes(Math.max(1, properties.getLoginWindowMinutes())).toMillis();
    this.maxFailures = Math.max(1, properties.getLoginMaxFailures());
  }

  public boolean isBlocked(String ip) {
    Deque<Long> queue = attempts.get(ip);
    if (queue == null) {
      return false;
    }
    long cutoff = System.currentTimeMillis() - windowMillis;
    synchronized (queue) {
      prune(queue, cutoff);
      return queue.size() >= maxFailures;
    }
  }

  public void recordFailure(String ip) {
    long now = System.currentTimeMillis();
    long cutoff = now - windowMillis;
    Deque<Long> queue = attempts.computeIfAbsent(ip, key -> new ArrayDeque<>());
    synchronized (queue) {
      prune(queue, cutoff);
      queue.addLast(now);
    }
  }

  public void reset(String ip) {
    attempts.remove(ip);
  }

  private void prune(Deque<Long> queue, long cutoff) {
    while (!queue.isEmpty() && queue.peekFirst() < cutoff) {
      queue.pollFirst();
    }
  }
}
