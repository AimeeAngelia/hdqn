import type { SystemInfo } from './common'

export interface SetupStatus {
  setupRequired: boolean
  siteName: string
  siteShortName: string
  siteSubtitle: string
  siteFooter: string
  defaultTheme: 'light' | 'dark' | 'system'
  systems: SystemInfo[]
}

export interface SetupCompleteInput {
  adminUsername: string
  adminDisplayName: string
  adminPassword: string
  siteName: string
  siteShortName: string
  siteSubtitle: string
  siteFooter: string
  defaultTheme: 'light' | 'dark' | 'system'
  sessionDays: number
  cookieSecure: 'auto' | 'always' | 'never'
  enabledSystems: string[]
  seedDefaultDicts: boolean
  createInitialIssue: boolean
  initialWeekLabel?: string
  initialDateRange?: string
  semesterName?: string
  semesterStartDate?: string
  semesterTotalWeeks?: number
  semesterReminderEnabled?: boolean
}

export type SemesterState = 'unconfigured' | 'upcoming' | 'active' | 'expiring' | 'expired'

export interface SemesterStatus {
  semesterName: string
  startDate: string
  totalWeeks: number
  endDate: string
  reminderEnabled: boolean
  reminderLeadDays: number
  state: SemesterState
  currentWeek: number | null
  currentWeekLabel: string
  currentWeekRange: string
  daysRemaining: number
  daysUntilStart: number
  shouldRemind: boolean
  reminderMessage: string
}

export interface SemesterUpdateInput {
  semesterName: string
  startDate: string
  totalWeeks: number
  reminderEnabled: boolean
  reminderLeadDays: number
}

export interface SiteSettings {
  siteName: string
  siteShortName: string
  siteSubtitle: string
  siteFooter: string
  defaultTheme: 'light' | 'dark' | 'system'
  sessionDays: number
  cookieSecure: 'auto' | 'always' | 'never'
  systems: SystemInfo[]
}

export interface SiteSettingsInput {
  siteName: string
  siteShortName: string
  siteSubtitle: string
  siteFooter: string
  defaultTheme: 'light' | 'dark' | 'system'
  sessionDays: number
  cookieSecure: 'auto' | 'always' | 'never'
  systems: { code: string; enabled: boolean }[]
}

export interface TableCount {
  table: string
  rows: number
}

export interface DbInfo {
  engine: string
  version: string
  host: string
  port: string
  database: string
  username: string
  overrideActive: boolean
  poolActive: number
  poolIdle: number
  poolMax: number
  tableCounts: TableCount[]
  totalRows: number
  databaseSizeBytes: number
}

export interface RuntimeInfo {
  appVersion: string
  javaVersion: string
  osName: string
  uptimeSeconds: number
  memoryUsedMb: number
  memoryMaxMb: number
  uploadDir: string
  uploadFileCount: number
  uploadSizeBytes: number
  dataDir: string
  backupCount: number
}

export interface SystemOpsInfo {
  database: DbInfo
  runtime: RuntimeInfo
}

export interface DbConfigInput {
  dbType: 'mysql' | 'sqlite'
  host?: string
  port?: number
  dbName?: string
  username?: string
  password?: string
  useSsl?: boolean
  sqlitePath?: string
  migrateData: boolean
}

export interface DbTestResult {
  reachable: boolean
  message: string
  serverVersion: string
  latencyMs: number
  hasExistingTables: boolean
  existingUserCount: number
}

export interface DbSwitchResult {
  migrated: boolean
  migratedRows: number
  restartRequired: boolean
  overridePath: string
}

export interface BackupItem {
  filename: string
  sizeBytes: number
  createdAt: string
  label: string
  totalRows: number
  includeUploads: boolean
  uploadFiles: number
}

export interface RestoreResult {
  safetyBackupFile: string
  restoredRows: number
  restoredFiles: number
}

export interface RestartResult {
  restarting: boolean
  message: string
}
