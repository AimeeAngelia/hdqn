package cn.edu.henu.youth.common;

import java.sql.SQLException;
import org.springframework.dao.DataAccessException;

/**
 * 统一识别 MySQL 8 与 H2（MySQL 模式）的唯一约束 / 外键约束冲突。
 */
public final class SqlErrors {

  private SqlErrors() {
  }

  public static boolean isUniqueViolation(DataAccessException error) {
    SQLException sql = unwrap(error);
    if (sql == null) {
      return false;
    }
    int code = sql.getErrorCode();
    String state = sql.getSQLState();
    return code == 1062 || code == 23505 || "23505".equals(state);
  }

  public static boolean isForeignKeyViolation(DataAccessException error) {
    SQLException sql = unwrap(error);
    if (sql == null) {
      return false;
    }
    int code = sql.getErrorCode();
    String state = sql.getSQLState();
    return code == 1451 || code == 1452 || code == 23503 || code == 23506
        || "23503".equals(state) || "23506".equals(state);
  }

  public static boolean isConstraintViolation(DataAccessException error) {
    return isUniqueViolation(error) || isForeignKeyViolation(error);
  }

  private static SQLException unwrap(Throwable error) {
    Throwable current = error;
    while (current != null) {
      if (current instanceof SQLException sql) {
        return sql;
      }
      current = current.getCause();
    }
    return null;
  }
}
