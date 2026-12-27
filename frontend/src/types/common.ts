export type SystemCode = 'admin' | 'ledger' | 'equipment' | 'weekly'
export type BusinessSystemCode = 'ledger' | 'equipment' | 'weekly'
export type SystemRole = 'admin' | 'manager' | 'member' | 'editor' | 'dept_reporter' | 'college_reporter'
export type Role = 'super_admin' | SystemRole

export interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

export interface PageResponse<T> {
  items: T[]
  total: number
  page: number
  pageSize: number
}

export interface User {
  id: number
  username: string
  displayName: string
  superAdmin: boolean
  systemRoles: Partial<Record<BusinessSystemCode, SystemRole>>
  accessibleSystems?: SystemCode[]
  currentScopeRole?: Role | null
  sharedAcrossSystems?: boolean
  departmentId: number | null
  departmentName?: string | null
  defaultUnitType?: 'school' | 'college' | null
  defaultUnitId?: number | null
  defaultUnitName?: string | null
  phone: string | null
  active: boolean
  createdAt: string
  updatedAt?: string
}

export interface UserInput {
  username?: string
  displayName: string
  password?: string
  superAdmin?: boolean
  systemRoles?: Partial<Record<BusinessSystemCode, SystemRole>>
  role?: SystemRole
  departmentId?: number | null
  defaultUnitType?: 'school' | 'college' | null
  defaultUnitId?: number | null
  phone?: string | null
  active?: boolean
}

export type DictType =
  | 'departments'
  | 'planCategories'
  | 'categories'
  | 'locations'
  | 'committeeUnits'
  | 'colleges'

export interface DictItem {
  id: number
  name: string
  createdAt: string
}

export interface SystemInfo {
  code: BusinessSystemCode
  name: string
  description: string | null
  sortOrder: number
  enabled: boolean
}

export interface SystemSummary {
  code: BusinessSystemCode
  name: string
  description: string | null
  memberCount: number
  adminCount: number
}

export interface AuditLog {
  id: number
  systemCode: SystemCode | string
  module: 'auth' | 'ledger' | 'equipment' | 'weekly' | 'system' | string
  userId: number | null
  username: string
  displayName: string | null
  role: Role | string | null
  action: string
  entity: string | null
  entityId: number | null
  summary: string
  detail: Record<string, unknown> | string | null
  ip: string | null
  createdAt: string
}

export interface PlatformOverview {
  totalUsers: number
  activeUsers: number
  superAdmins: number
  systems: SystemSummary[]
  recentLogs: AuditLog[]
}

export interface LogQuery {
  systemCode?: string
  module?: string
  userFilter?: string
  action?: string
  entity?: string
  entityId?: number
  from?: string
  to?: string
  keyword?: string
  page?: number
  pageSize?: number
}

export interface LogResult extends PageResponse<AuditLog> {
  users: string[]
}

export interface ImportResult {
  inserted: number
  skipped: number
  errors: string[]
  linked?: number
}

export interface Owned {
  ownerId: number | null
  ownerName: string | null
  ownerUsername: string | null
}
