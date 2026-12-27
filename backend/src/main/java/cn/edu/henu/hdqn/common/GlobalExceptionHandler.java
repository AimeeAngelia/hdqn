package cn.edu.henu.hdqn.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  public ResponseEntity<ApiResponse<Void>> handleApi(ApiException error) {
    return ResponseEntity.status(error.getStatus())
        .body(ApiResponse.error(error.getStatus(), error.getMessage()));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException error) {
    FieldError fieldError = error.getBindingResult().getFieldError();
    String msg = fieldError != null && fieldError.getDefaultMessage() != null
        ? fieldError.getDefaultMessage()
        : "参数校验未通过";
    return ResponseEntity.badRequest().body(ApiResponse.error(400, msg));
  }

  @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
  public ResponseEntity<ApiResponse<Void>> handleBadInput(Exception error) {
    return ResponseEntity.badRequest().body(ApiResponse.error(400, "请求参数格式不正确"));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ApiResponse<Void>> handleIntegrity(DataIntegrityViolationException error) {
    if (SqlErrors.isUniqueViolation(error)) {
      return ResponseEntity.status(HttpStatus.CONFLICT)
          .body(ApiResponse.error(409, "数据已存在，请勿重复提交"));
    }
    if (SqlErrors.isForeignKeyViolation(error)) {
      return ResponseEntity.status(HttpStatus.CONFLICT)
          .body(ApiResponse.error(409, "数据仍被其他记录引用，无法执行此操作"));
    }
    log.warn("数据完整性异常", error);
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiResponse.error(409, "数据冲突或约束未满足"));
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ResponseEntity<ApiResponse<Void>> handleUploadTooLarge(MaxUploadSizeExceededException error) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
        .body(ApiResponse.error(413, "上传文件大小超过限制（单张图片最大 10MB）"));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ApiResponse<Void>> handleNotFound(NoResourceFoundException error) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiResponse.error(404, "接口或资源不存在"));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception error) {
    log.error("未处理的服务器异常", error);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(ApiResponse.error(500, "服务器内部错误，请稍后再试"));
  }
}
