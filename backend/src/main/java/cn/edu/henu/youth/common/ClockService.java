package cn.edu.henu.youth.common;

import cn.edu.henu.youth.config.AppProperties;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/**
 * 统一时钟服务：所有「今天 / 当月 / 逾期天数」严格遵循配置的业务时区（默认 Asia/Shanghai）。
 */
@Component
public class ClockService {

  private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
  private final ZoneId zone;

  public ClockService(AppProperties properties) {
    String tz = properties.getTimezone();
    this.zone = (tz == null || tz.isBlank()) ? ZoneId.of("Asia/Shanghai") : ZoneId.of(tz.trim());
  }

  public ZoneId zone() {
    return zone;
  }

  public LocalDate today() {
    return LocalDate.now(zone);
  }

  public String todayText() {
    return today().format(DATE_FMT);
  }

  public LocalDateTime now() {
    return LocalDateTime.now(zone).withNano(0);
  }

  public String currentMonth() {
    return YearMonth.now(zone).toString();
  }

  public long diffDays(LocalDate from, LocalDate to) {
    if (from == null || to == null) {
      return Long.MAX_VALUE / 4;
    }
    return ChronoUnit.DAYS.between(from, to);
  }
}
