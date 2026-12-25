export type Role = 'admin' | 'manager' | 'user'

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
  role: Role
  departmentId: number | null
  departmentName?: string | null
  phone: string | null
  active: boolean
  createdAt: string
  updatedAt?: string
}

export interface UserInput {
  username?: string
  displayName: string
  password?: string
  role: Role
  departmentId?: number | null
  phone?: string | null
  active?: boolean
}

export type DictType = 'departments' | 'categories' | 'locations'

export interface DictItem {
  id: number
  name: string
  createdAt: string
}

export interface AuditLog {
  id: number
  module: 'auth' | 'ledger' | 'equipment' | 'system' | string
  userId: number | null
  username: string
  displayName: string | null
  role: Role | null
  action: string
  entity: string | null
  entityId: number | null
  summary: string
  detail: Record<string, unknown> | string | null
  ip: string | null
  createdAt: string
}

export interface LogQuery {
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
