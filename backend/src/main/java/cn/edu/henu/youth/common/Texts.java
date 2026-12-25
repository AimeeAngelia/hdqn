package cn.edu.henu.youth.common;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 文本清洗、日期解析、标题归一化与多人署名工具。
 */
public final class Texts {

  public static final Map<String, String> ARTICLE_STATUS_LABEL = Map.of(
      "draft", "未排版",
      "laid_out", "已排版未发表",
      "published", "已发表");

  public static final Map<String, String> ROLE_LABEL = Map.of(
      "admin", "管理员",
      "manager", "设备库管",
      "user", "普通用户");

  private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

  private Texts() {
  }

  public static String clean(String value, int max) {
    if (value == null) {
      return null;
    }
    String text = value.replace("\u0000", "").trim();
    if (text.isEmpty()) {
      return null;
    }
    return text.length() > max ? text.substring(0, max) : text;
  }

  public static String cleanOrEmpty(String value, int max) {
    String cleaned = clean(value, max);
    return cleaned == null ? "" : cleaned;
  }

  /** 标题归一化：去除空白、全半角标点、书名号等并转小写，用于去重与自动关联计划。 */
  public static String normTitle(String value) {
    if (value == null) {
      return "";
    }
    return value.replaceAll("[\\s\\u3000《》「」『』“”\"'’‘·•,，.。!！?？:：;；\\-—_()（）\\[\\]【】|\\\\/]", "")
        .toLowerCase();
  }

  /** 多人署名拆分：兼容中英文逗号、顿号、分号、斜杠、竖线。 */
  public static List<String> splitPeople(String value) {
    if (value == null || value.isBlank()) {
      return List.of();
    }
    LinkedHashSet<String> parts = new LinkedHashSet<>();
    for (String part : value.split("[,，、;；/|]")) {
      String name = part.trim();
      if (!name.isEmpty()) {
        parts.add(name);
      }
    }
    return new ArrayList<>(parts);
  }

  public static String cleanPeople(String value, int max) {
    List<String> parts = splitPeople(value);
    if (parts.isEmpty()) {
      return null;
    }
    String joined = String.join(",", parts);
    return joined.length() > max ? joined.substring(0, max) : joined;
  }

  public static LocalDate parseDate(String value) {
    if (value == null) {
      return null;
    }
    String text = value.trim();
    if (text.length() < 10) {
      return null;
    }
    try {
      return LocalDate.parse(text.substring(0, 10), DATE_FMT);
    } catch (DateTimeParseException error) {
      return null;
    }
  }

  public static YearMonth parseMonth(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return YearMonth.parse(value.trim());
    } catch (DateTimeParseException error) {
      return null;
    }
  }

  public static String formatDate(LocalDate date) {
    return date == null ? null : date.format(DATE_FMT);
  }

  public static String normalizeArticleStatus(String value) {
    String text = value == null ? "" : value.trim();
    if (text.isEmpty()) {
      return "draft";
    }
    return switch (text) {
      case "未排版", "草稿", "draft" -> "draft";
      case "已排版未发表", "已排版", "待发表", "laid_out" -> "laid_out";
      case "已发表", "published" -> "published";
      default -> switch (text.toLowerCase()) {
        case "draft" -> "draft";
        case "laid_out" -> "laid_out";
        case "published" -> "published";
        default -> null;
      };
    };
  }

  public static boolean isHttpUrl(String url) {
    if (url == null) {
      return false;
    }
    String lower = url.toLowerCase();
    return lower.startsWith("http://") || lower.startsWith("https://");
  }
}
