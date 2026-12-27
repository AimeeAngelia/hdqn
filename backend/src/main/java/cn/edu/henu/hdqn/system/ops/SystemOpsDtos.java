package cn.edu.henu.hdqn.system.ops;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class SystemOpsDtos {

  private SystemOpsDtos() {
  }

  public record TableCountView(
      String table,
      long rows) {
  }

  public record DbInfoView(
      String engine,
      String version,
      String host,
      String port,
      String database,
      String username,
      boolean overrideActive,
      int poolActive,
      int poolIdle,
      int poolMax,
      List<TableCountView> tableCounts,
      long totalRows,
      long databaseSizeBytes) {
  }

  public record RuntimeInfoView(
      String appVersion,
      String javaVersion,
      String osName,
      long uptimeSeconds,
      long memoryUsedMb,
      long memoryMaxMb,
      String uploadDir,
      long uploadFileCount,
      long uploadSizeBytes,
      String dataDir,
      int backupCount) {
  }

  public record SystemOpsInfoView(
      DbInfoView database,
      RuntimeInfoView runtime) {
  }

  public record DbConfigInput(
      @NotBlank(message = "请填写数据库地址") @Size(max = 128) String host,
      @Min(1) @Max(65535) int port,
      @NotBlank(message = "请填写数据库名称")
      @Pattern(regexp = "^[a-zA-Z0-9_$-]{1,64}$", message = "数据库名称格式无效")
      String dbName,
      @NotBlank(message = "请填写数据库用户名") @Size(max = 64) String username,
      @NotBlank(message = "请填写数据库密码") @Size(max = 256) String password,
      boolean useSsl,
      boolean migrateData) {
  }

  public record DbTestResultView(
      boolean reachable,
      String message,
      String serverVersion,
      long latencyMs,
      boolean hasExistingTables,
      long existingUserCount) {
  }

  public record DbSwitchResultView(
      boolean migrated,
      long migratedRows,
      boolean restartRequired,
      String overridePath) {
  }

  public record BackupCreateInput(
      @Size(max = 40) String label,
      boolean includeUploads) {
  }

  public record BackupItemView(
      String filename,
      long sizeBytes,
      String createdAt,
      String label,
      long totalRows,
      boolean includeUploads,
      int uploadFiles) {
  }

  public record RestoreResultView(
      String safetyBackupFile,
      long restoredRows,
      int restoredFiles) {
  }

  public record BackupManifest(
      String version,
      String createdAt,
      String label,
      String engine,
      boolean includeUploads,
      List<TableCountView> tableCounts,
      long totalRows,
      int uploadFiles,
      String dataSha256) {
  }

  public record RestartResultView(
      boolean restarting,
      String message) {
  }
}
