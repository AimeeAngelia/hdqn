package cn.edu.henu.hdqn.weekly.file;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/weekly/files")
@RequireSystem(SystemRegistry.WEEKLY)
public class WeeklyFileController {

  private final WeeklyFileService service;

  public WeeklyFileController(WeeklyFileService service) {
    this.service = service;
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ApiResponse<WeeklyFileView> upload(
      @RequestParam("file") MultipartFile file,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user) {
    return ApiResponse.ok(service.uploadImage(file, user));
  }

  @GetMapping("/{id}")
  public ResponseEntity<Resource> download(@PathVariable long id) {
    WeeklyFileService.LoadedFile loaded = service.load(id);
    String encodedName = URLEncoder.encode(loaded.meta().originalName(), StandardCharsets.UTF_8)
        .replace("+", "%20");
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(loaded.meta().contentType()))
        .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePrivate())
        .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename*=UTF-8''" + encodedName)
        .body(loaded.resource());
  }
}
