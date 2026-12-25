import type { AuditLog } from './common'

export type DeviceStatus = 'available' | 'borrowed' | 'repair' | 'retired'
export type BorrowStatus = 'pending' | 'approved' | 'rejected' | 'returned' | 'cancelled'
export type RepairStatus = 'pending' | 'repairing' | 'done'

export interface Device {
  id: number
  code: string
  name: string
  model: string | null
  spec: string | null
  category_id: number | null
  category_name: string | null
  location_id: number | null
  location_name: string | null
  status: DeviceStatus
  owner: string | null
  purchase_date: string | null
  price: number | null
  supplier: string | null
  note: string | null
  created_at: string
  updated_at: string
}

export interface DeviceOption {
  id: number
  code: string
  name: string
  model: string | null
  status: DeviceStatus
}

export interface DeviceInput {
  code?: string
  name: string
  model?: string | null
  spec?: string | null
  category_id?: number | null
  location_id?: number | null
  owner?: string | null
  purchase_date?: string | null
  price?: number | null
  supplier?: string | null
  note?: string | null
}

export interface DeviceDetail extends Device {
  borrows: BorrowRecord[]
  repairs: RepairRecord[]
  logs: AuditLog[]
}

export interface BorrowRecord {
  id: number
  device_id: number
  device_code: string
  device_name: string
  device_model: string | null
  applicant_id: number
  applicant_name: string
  borrower_name: string
  department_id: number | null
  department_name: string | null
  purpose: string | null
  borrow_date: string | null
  expected_return_date: string
  actual_return_date: string | null
  status: BorrowStatus
  approver_id: number | null
  approver_name: string | null
  condition_out: string | null
  condition_in: 'good' | 'minor' | 'bad' | null
  note: string | null
  reject_reason: string | null
  return_note: string | null
  is_overdue: boolean
  overdue_days: number
  created_at: string
}

export interface RepairRecord {
  id: number
  device_id: number
  device_code?: string
  device_name?: string
  reporter_id: number
  reporter_name: string
  description: string
  status: RepairStatus
  result: string | null
  created_at: string
  resolved_at: string | null
}

export interface PageResult<T> {
  items: T[]
  total: number
  page: number
  page_size: number
}

export interface EquipmentStats {
  totals: {
    devices: number
    available: number
    borrowed: number
    repair: number
    retired: number
    users: number
    pending_borrows: number
    overdue: number
    repairing: number
  }
  trend: { date: string; borrows: number; returns: number }[]
  category_dist: { name: string; value: number }[]
  overdue_list: {
    id: number
    borrower_name: string
    expected_return_date: string
    purpose: string | null
    device_code: string
    device_name: string
    applicant_name: string
    overdue_days: number
  }[]
  recent_borrows: {
    id: number
    status: BorrowStatus
    borrow_date: string | null
    expected_return_date: string
    borrower_name: string
    device_code: string
    device_name: string
    is_overdue: boolean
    created_at: string
  }[]
  recent_logs: AuditLog[]
}
