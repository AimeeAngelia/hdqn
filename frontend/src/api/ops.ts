import { request } from './http'
import type { User } from '../types/common'
import type {
  BackupItem,
  DbConfigInput,
  DbSwitchResult,
  DbTestResult,
  RestartResult,
  RestoreResult,
  SemesterStatus,
  SemesterUpdateInput,
  SetupCompleteInput,
  SetupStatus,
  SiteSettings,
  SiteSettingsInput,
  SystemOpsInfo,
} from '../types/ops'

export const opsApi = {
  setupStatus: () => request<SetupStatus>('/setup/status'),
  completeSetup: (input: SetupCompleteInput) =>
    request<User>('/setup/complete', { method: 'POST', body: input }),

  getInfo: () => request<SystemOpsInfo>('/system/ops/info'),
  getSettings: () => request<SiteSettings>('/system/ops/settings'),
  updateSettings: (input: SiteSettingsInput) =>
    request<SiteSettings>('/system/ops/settings', { method: 'PUT', body: input }),

  testDb: (input: DbConfigInput) =>
    request<DbTestResult>('/system/ops/db/test', { method: 'POST', body: input }),
  switchDb: (input: DbConfigInput) =>
    request<DbSwitchResult>('/system/ops/db/switch', { method: 'POST', body: input }),
  clearDbOverride: () =>
    request<void>('/system/ops/db/override', { method: 'DELETE' }),

  listBackups: () => request<BackupItem[]>('/system/ops/backups'),
  createBackup: (label: string, includeUploads: boolean) =>
    request<BackupItem>('/system/ops/backups', {
      method: 'POST',
      body: { label, includeUploads },
    }),
  downloadBackupUrl: (filename: string) =>
    `/api/v1/system/ops/backups/${encodeURIComponent(filename)}`,
  deleteBackup: (filename: string) =>
    request<void>(`/system/ops/backups/${encodeURIComponent(filename)}`, { method: 'DELETE' }),
  restoreBackup: (filename: string) =>
    request<RestoreResult>(`/system/ops/backups/${encodeURIComponent(filename)}/restore`, {
      method: 'POST',
    }),
  restoreUpload: async (file: File): Promise<RestoreResult> => {
    const form = new FormData()
    form.append('file', file)
    const res = await fetch('/api/v1/system/ops/backups/restore-upload', {
      method: 'POST',
      body: form,
      credentials: 'same-origin',
    })
    const json = (await res.json()) as { code: number; message: string; data: RestoreResult }
    if (!res.ok || json.code !== 0) {
      throw new Error(json.message || '上传恢复失败')
    }
    return json.data
  },

  triggerRestart: () => request<RestartResult>('/system/ops/restart', { method: 'POST' }),

  getSemester: () => request<SemesterStatus>('/system/semester'),
  updateSemester: (input: SemesterUpdateInput) =>
    request<SemesterStatus>('/system/ops/semester', { method: 'PUT', body: input }),
  toggleSemesterReminder: (enabled: boolean) =>
    request<SemesterStatus>('/system/ops/semester/reminder', {
      method: 'PUT',
      body: { enabled },
    }),
}
