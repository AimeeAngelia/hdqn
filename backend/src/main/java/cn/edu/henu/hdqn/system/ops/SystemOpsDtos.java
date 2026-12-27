package cn.edu.henu.hdqn.system.ops;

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
      String dbType,
      String host,
      Integer port,
      String dbName,
      String username,
      String password,
      boolean useSsl,
      String sqlitePath,
      boolean migrateData) {

    public boolean isSqlite() {
      return dbType != null && "sqlite".equalsIgnoreCase(dbType.trim());
    }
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
