package cn.edu.henu.hdqn.system.ops;

import cn.edu.henu.hdqn.common.ApiResponse;
import cn.edu.henu.hdqn.security.AuthInterceptor;
import cn.edu.henu.hdqn.security.AuthUser;
import cn.edu.henu.hdqn.security.ClientIp;
import cn.edu.henu.hdqn.security.RequireSystem;
import cn.edu.henu.hdqn.security.SystemRegistry;
import cn.edu.henu.hdqn.system.audit.AuditService;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.BackupCreateInput;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.BackupItemView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.DbConfigInput;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.DbSwitchResultView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.DbTestResultView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.RestartResultView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.RestoreResultView;
import cn.edu.henu.hdqn.system.ops.SystemOpsDtos.SystemOpsInfoView;
import cn.edu.henu.hdqn.system.settings.PlatformSettingsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/system/ops")
@RequireSystem(SystemRegistry.ADMIN)
public class SystemOpsController {

  private final SystemOpsService ops;
  private final DatabaseBackupService backups;
  private final PlatformSettingsService settings;
  private final AuditService audit;

  public SystemOpsController(SystemOpsService ops, DatabaseBackupService backups,
      PlatformSettingsService settings, AuditService audit) {
    this.ops = ops;
    this.backups = backups;
    this.settings = settings;
    this.audit = audit;
  }

  @GetMapping("/info")
  public ApiResponse<SystemOpsInfoView> info() {
    return ApiResponse.ok(ops.getInfo());
  }

  @GetMapping("/settings")
  public ApiResponse<PlatformSettingsService.SiteSettingsView> getSettings() {
    return ApiResponse.ok(settings.getAdminSettings());
  }

  @PutMapping("/settings")
  public ApiResponse<PlatformSettingsService.SiteSettingsView> updateSettings(
      @Valid @RequestBody PlatformSettingsService.UpdateSiteSettingsInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(settings.updateAdminSettings(input, user, ClientIp.of(request)));
  }

  @GetMapping("/semester")
  public ApiResponse<PlatformSettingsService.SemesterStatusView> getSemester() {
    return ApiResponse.ok(settings.getSemesterStatus());
  }

  @PutMapping("/semester")
  public ApiResponse<PlatformSettingsService.SemesterStatusView> updateSemester(
      @Valid @RequestBody PlatformSettingsService.UpdateSemesterInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(settings.updateSemester(input, user, ClientIp.of(request)));
  }

  @PutMapping("/semester/reminder")
  public ApiResponse<PlatformSettingsService.SemesterStatusView> toggleSemesterReminder(
      @Valid @RequestBody PlatformSettingsService.ToggleReminderInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(settings.toggleSemesterReminder(input.enabled(), user, ClientIp.of(request)));
  }

  @PostMapping("/db/test")
  public ApiResponse<DbTestResultView> testDb(@Valid @RequestBody DbConfigInput input) {
    return ApiResponse.ok(ops.testConnection(input));
  }

  @PostMapping("/db/switch")
  public ApiResponse<DbSwitchResultView> switchDb(
      @Valid @RequestBody DbConfigInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(ops.switchDatabase(input, user, ClientIp.of(request)));
  }

  @DeleteMapping("/db/override")
  public ApiResponse<Void> clearDbOverride(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    ops.clearOverride(user, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @GetMapping("/backups")
  public ApiResponse<List<BackupItemView>> listBackups() {
    return ApiResponse.ok(backups.listBackups());
  }

  @PostMapping("/backups")
  public ApiResponse<BackupItemView> createBackup(
      @Valid @RequestBody(required = false) BackupCreateInput input,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    String label = input != null ? input.label() : "";
    boolean includeUploads = input == null || input.includeUploads();
    BackupItemView created = backups.createBackup(label, includeUploads);
    audit.log(SystemRegistry.ADMIN, "system", user, "ops.backup_create", "backup", null,
        "创建全量备份：" + created.filename() + "（" + created.totalRows() + " 条记录）", created, ClientIp.of(request));
    return ApiResponse.ok(created);
  }

  @GetMapping("/backups/{filename}")
  public ResponseEntity<Resource> downloadBackup(@PathVariable String filename) throws IOException {
    Path file = backups.resolveSafeBackupFile(filename);
    long size = Files.size(file);
    InputStreamResource resource = new InputStreamResource(Files.newInputStream(file));
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .contentLength(size)
        .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.getFileName() + "\"")
        .body(resource);
  }

  @DeleteMapping("/backups/{filename}")
  public ApiResponse<Void> deleteBackup(
      @PathVariable String filename,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    backups.deleteBackup(filename);
    audit.log(SystemRegistry.ADMIN, "system", user, "ops.backup_delete", "backup", null,
        "删除备份文件：" + filename, null, ClientIp.of(request));
    return ApiResponse.ok();
  }

  @PostMapping("/backups/{filename}/restore")
  public ApiResponse<RestoreResultView> restoreBackup(
      @PathVariable String filename,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    RestoreResultView result = backups.restoreFromExisting(filename);
    audit.log(SystemRegistry.ADMIN, "system", user, "ops.backup_restore", "backup", null,
        "从备份恢复数据：" + filename + "（恢复 " + result.restoredRows() + " 条记录，安全回滚点："
            + result.safetyBackupFile() + "）",
        result, ClientIp.of(request));
    return ApiResponse.ok(result);
  }

  @PostMapping(value = "/backups/restore-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ApiResponse<RestoreResultView> restoreUpload(
      @RequestParam("file") MultipartFile file,
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) throws IOException {
    RestoreResultView result = backups.restoreFromUpload(file.getInputStream());
    audit.log(SystemRegistry.ADMIN, "system", user, "ops.backup_restore_upload", "backup", null,
        "从上传备份包恢复数据：" + file.getOriginalFilename() + "（恢复 " + result.restoredRows() + " 条记录）",
        result, ClientIp.of(request));
    return ApiResponse.ok(result);
  }

  @PostMapping("/restart")
  public ApiResponse<RestartResultView> restart(
      @RequestAttribute(AuthInterceptor.CURRENT_USER) AuthUser user,
      HttpServletRequest request) {
    return ApiResponse.ok(ops.triggerRestart(user, ClientIp.of(request)));
  }
}
