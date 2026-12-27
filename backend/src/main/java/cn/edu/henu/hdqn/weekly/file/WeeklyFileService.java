package cn.edu.henu.hdqn.weekly.file;

import cn.edu.henu.hdqn.common.ApiException;
import cn.edu.henu.hdqn.common.ClockService;
import cn.edu.henu.hdqn.common.Texts;
import cn.edu.henu.hdqn.config.AppProperties;
import cn.edu.henu.hdqn.security.AuthUser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class WeeklyFileService {

  private static final long MAX_BYTES = 10L * 1024L * 1024L;
  private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

  private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
      "image/jpeg", "jpg",
      "image/jpg", "jpg",
      "image/png", "png",
      "image/webp", "webp",
      "image/gif", "gif");

  private final WeeklyFileRepository files;
  private final AppProperties properties;
  private final ClockService clock;

  public WeeklyFileService(WeeklyFileRepository files, AppProperties properties, ClockService clock) {
    this.files = files;
    this.properties = properties;
    this.clock = clock;
  }

  public WeeklyFileView uploadImage(MultipartFile file, AuthUser user) {
    if (file == null || file.isEmpty()) {
      throw ApiException.badRequest("请选择要上传的图片文件");
    }
    if (file.getSize() > MAX_BYTES) {
      throw ApiException.badRequest("单张图片大小不能超过 10MB");
    }
    String rawContentType = file.getContentType() == null ? "" : file.getContentType().trim().toLowerCase();
    int semi = rawContentType.indexOf(';');
    if (semi >= 0) {
      rawContentType = rawContentType.substring(0, semi).trim();
    }
    String ext = ALLOWED_CONTENT_TYPES.get(rawContentType);
    if (ext == null) {
      throw ApiException.badRequest("仅支持上传 JPG、PNG、WEBP 或 GIF 格式图片");
    }
    String normalizedContentType = "image/jpg".equals(rawContentType) ? "image/jpeg" : rawContentType;
    String originalName = Texts.clean(file.getOriginalFilename(), 200);
    if (originalName == null) {
      originalName = "image." + ext;
    }

    String monthDir = LocalDate.now().format(MONTH_FMT);
    String storedName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
    String relativePath = monthDir + "/" + storedName;

    Path root = storageRoot();
    Path target = root.resolve(relativePath).normalize();
    if (!target.startsWith(root)) {
      throw ApiException.badRequest("非法文件路径");
    }

    try {
      Files.createDirectories(target.getParent());
      file.transferTo(target);
    } catch (IOException error) {
      throw new ApiException(500, "保存图片文件失败：" + error.getMessage());
    }

    long id = files.insert(originalName, normalizedContentType, file.getSize(), relativePath, user.id(), clock.now());
    WeeklyFileRepository.StoredFile stored = files.findById(id);
    return stored.toView();
  }

  public record LoadedFile(WeeklyFileRepository.StoredFile meta, Resource resource) {
  }

  public LoadedFile load(long id) {
    WeeklyFileRepository.StoredFile meta = files.findById(id);
    if (meta == null) {
      throw ApiException.notFound("图片文件不存在");
    }
    Path root = storageRoot();
    Path target = root.resolve(meta.storagePath()).normalize();
    if (!target.startsWith(root) || !Files.exists(target) || !Files.isReadable(target)) {
      throw ApiException.notFound("图片文件已丢失或不可读");
    }
    return new LoadedFile(meta, new FileSystemResource(target));
  }

  private Path storageRoot() {
    String base = properties.getUploadDir();
    if (base == null || base.isBlank()) {
      base = "./uploads";
    }
    return Path.of(base, "weekly").toAbsolutePath().normalize();
  }
}
