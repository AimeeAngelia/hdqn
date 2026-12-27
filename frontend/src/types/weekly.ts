import type { AuditLog } from './common'

export type WeeklyIssueStatus = 'draft' | 'collecting' | 'reviewing' | 'published' | 'archived'
export type WeeklyLevel = 'school' | 'college'
export type WeeklyActivityStatus = 'draft' | 'pending' | 'approved' | 'rejected'
export type WeeklySignupMode = 'none' | 'required' | 'ticket'
export type PosterOrientation = 'landscape' | 'portrait' | 'photo'

export interface WeeklyFileView {
  id: number
  originalName: string
  contentType: string
  fileSize: number
  url: string
  uploaderId: number
  createdAt: string
}

export interface WeeklyIssue {
  id: number
  weekLabel: string
  dateRange: string
  titlePreview: string | null
  status: WeeklyIssueStatus
  submitDeadline: string | null
  introText: string | null
  outroRed: string | null
  outroDark: string | null
  endWord: string
  creatorId: number | null
  totalCount: number
  approvedCount: number
  pendingCount: number
  schoolCount: number
  collegeCount: number
  createdAt: string
  updatedAt: string
}

export interface WeeklyIssueInput {
  weekLabel: string
  dateRange: string
  titlePreview?: string | null
  submitDeadline?: string | null
  introText?: string | null
  outroRed?: string | null
  outroDark?: string | null
  endWord?: string | null
  status?: WeeklyIssueStatus
}

export interface SpeakerItem {
  name: string
  title?: string | null
  bio?: string | null
}

export interface PosterItem {
  fileId: number
  url?: string
  orientation: PosterOrientation
  allowArticleUse: boolean
}

export interface WeeklyActivity {
  id: number
  issueId: number
  issueLabel: string | null
  level: WeeklyLevel
  unitId: number | null
  unitName: string
  jointUnits: string | null
  title: string
  theme: string
  activityDate: string
  endDate: string | null
  startTime: string
  endTime: string | null
  timeNote: string | null
  formattedTime: string
  campuses: string[]
  locationDetail: string
  hostUnit: string
  organizerUnit: string
  coOrganizerUnit: string | null
  highlights: string
  hasSpeaker: boolean
  speakers: SpeakerItem[]
  audienceTags: string[]
  audienceDetail: string | null
  signupMode: WeeklySignupMode
  signupChannel: string | null
  signupDeadline: string | null
  signupQrFileId: number | null
  signupQrUrl: string | null
  posters: PosterItem[]
  contactName: string
  contactPhone: string
  extraNote: string | null
  status: WeeklyActivityStatus
  reviewComment: string | null
  reviewerId: number | null
  reviewerName: string | null
  reviewedAt: string | null
  sortOrder: number
  ownerId: number
  ownerName: string | null
  ownerUsername: string | null
  createdAt: string
  updatedAt: string
}

export interface WeeklyActivityInput {
  issueId?: number | null
  level: WeeklyLevel
  unitId?: number | null
  unitName: string
  jointUnits?: string | null
  title: string
  theme: string
  activityDate: string
  endDate?: string | null
  startTime: string
  endTime?: string | null
  timeNote?: string | null
  campuses: string[]
  locationDetail: string
  hostUnit: string
  organizerUnit: string
  coOrganizerUnit?: string | null
  highlights: string
  hasSpeaker: boolean
  speakers: SpeakerItem[]
  audienceTags: string[]
  audienceDetail?: string | null
  signupMode: WeeklySignupMode
  signupChannel?: string | null
  signupDeadline?: string | null
  signupQrFileId?: number | null
  posters: PosterItem[]
  contactName: string
  contactPhone: string
  extraNote?: string | null
  saveAsDraft?: boolean
}

export interface WeeklyActivityQuery {
  issueId?: number
  level?: WeeklyLevel | 'all'
  unitId?: number
  status?: WeeklyActivityStatus | 'all'
  campus?: string
  keyword?: string
  mine?: boolean
  page?: number
  pageSize?: number
}

export interface WeeklyExportQuery {
  issueIds?: number[]
  levels?: WeeklyLevel[]
  unitIds?: number[]
  unitNames?: string[]
  statuses?: WeeklyActivityStatus[]
  campuses?: string[]
  campusMatchAll?: boolean
  dateFrom?: string
  dateTo?: string
  signupModes?: WeeklySignupMode[]
  hasSpeaker?: boolean | null
  hasPoster?: boolean | null
  audienceKeyword?: string
  keyword?: string
  sortBy?: 'date_asc' | 'date_desc' | 'unit_asc' | 'created_desc' | 'level_date'
}

export interface WeeklyDashboardTotals {
  totalActivities: number
  approvedCount: number
  pendingCount: number
  rejectedCount: number
  schoolCount: number
  collegeCount: number
  participatingSchoolUnits: number
  participatingCollegeUnits: number
  mySubmittedCount: number
}

export interface WeeklyTrendPoint {
  label: string
  schoolCount: number
  collegeCount: number
}

export interface NameCountItem {
  name: string
  count: number
}

export interface WeeklyDashboard {
  activeIssue: WeeklyIssue | null
  totals: WeeklyDashboardTotals
  schoolUnitStats: NameCountItem[]
  collegeUnitStats: NameCountItem[]
  issueTrend: WeeklyTrendPoint[]
  campusDistribution: NameCountItem[]
  recentLogs: AuditLog[]
}

export interface WeeklyBatchImportResult {
  inserted: number
  skipped: number
  errors: string[]
}

export const WEEKLY_CAMPUSES = ['明伦校区', '金明校区', '郑州龙子湖校区', '线上', '校外'] as const
export const WEEKLY_AUDIENCES = ['全校师生', '全校本科生', '研究生', '本院师生', '社团成员'] as const
