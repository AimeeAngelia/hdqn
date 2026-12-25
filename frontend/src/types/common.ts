export type Role = 'admin' | 'manager' | 'user'

export interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

export interface User {
  id: number
  username: string
  display_name: string
  role: Role
  department_id: number | null
  department_name?: string | null
  phone: string | null
  active: boolean
  created_at: string
  updated_at?: string
}

export interface UserInput {
  username?: string
  display_name: string
  password?: string
  role: Role
  department_id?: number | null
  phone?: string | null
  active?: boolean
}

export type DictType = 'departments' | 'categories' | 'locations'

export interface DictItem {
  id: number
  name: string
  created_at: string
}

export interface AuditLog {
  id: number
  module: 'auth' | 'ledger' | 'equipment' | 'system' | string
  user_id: number | null
  username: string
  display_name: string | null
  role: Role | null
  action: string
  entity: string | null
  entity_id: number | null
  summary: string
  detail: Record<string, unknown> | string | null
  ip: string | null
  created_at: string
}

export interface LogQuery {
  module?: string
  user?: string
  action?: string
  entity?: string
  from?: string
  to?: string
  keyword?: string
  page?: number
  page_size?: number
}

export interface LogResult {
  items: AuditLog[]
  total: number
  page: number
  page_size: number
  users: string[]
}

export interface ImportResult {
  inserted: number
  skipped: number
  errors: string[]
  linked?: number
}

export interface Owned {
  owner_id: number | null
  owner_name: string | null
  owner_username: string | null
}
